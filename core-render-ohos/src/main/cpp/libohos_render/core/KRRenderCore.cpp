/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2025 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

#include "libohos_render/core/KRRenderCore.h"

#include <chrono>
#include <cmath>
#include <functional>
#include <memory>
#include "libohos_render/core/KRRenderFactories.h"
#include "libohos_render/foundation/KRRect.h"
#include "libohos_render/layer/KRRenderLayerHandler.h"
#include "libohos_render/manager/KRArkTSManager.h"
#include "libohos_render/performance/memory/KRMemoryMonitor.h"
#include "libohos_render/scheduler/KRContextScheduler.h"
#include "libohos_render/scheduler/KRInputFirstGate.h"
#include "libohos_render/utils/KRConvertUtil.h"
#include "libohos_render/utils/KRRenderLoger.h"
#include "libohos_render/view/KRRenderView.h"
#include "libohos_render/manager/KRRenderManager.h"

EXTERN_C_START
KRRenderCValue com_tencent_kuikly_CallNative(
        int methodId, KRRenderCValue arg0, KRRenderCValue arg1, KRRenderCValue arg2,
        KRRenderCValue arg3, KRRenderCValue arg4, KRRenderCValue arg5) {
    // napi C ABI 边界：不再套 C++ catch，让异常原样冒到 K/N runtime。
    // 曾经在此处 catch → log → rethrow，虽然保留了 std::current_exception()，
    // 但 K/N 会因为观察到 "C++ 已 catch 过" 而不再触发 unhandled-exception hook，
    // 从而丢失 Kotlin 侧真正有价值的 Throwable class / message / Kotlin 栈。
    // 现在完全放弃 C++ 侧的诊断日志（tag/type/what），换取 K/N hook 的正常触发。
    return IKRRenderNativeContextHandler::DispatchCallNative(KRRenderValue::MakeBorrowed(arg0)->toAsciiString(), methodId,
            arg0, arg1, arg2, arg3, arg4, arg5);
}

CallKotlin callKotlin_;
int com_tencent_kuikly_SetCallKotlin(CallKotlin callKotlin) {
    callKotlin_ = callKotlin;
    return 0;
}

/**
 * 用于获取Native堆大小
 */
GetNativeHeapSize getNativeHeapSize_;
long long com_tencent_kuikly_SetGetNativeHeapSize(GetNativeHeapSize getNativeHeapSize) {
    getNativeHeapSize_ = getNativeHeapSize;
    return 0;
}

void com_tencent_kuikly_ScheduleContextTask(const char *pagerId, void (*onSchedule)(const char *pagerId)) {
    KRContextScheduler::ScheduleTask(
        0, [instanceId = std::string(pagerId), onSchedule]() { onSchedule(instanceId.c_str()); });
}

bool com_tencent_kuikly_IsCurrentOnContextThread(const char *pagerId) {
    return KRContextScheduler::IsCurrentOnContextThread();
}
EXTERN_C_END

/**
 * 一次手势或动画里逐帧连续触发、且支持同步的事件。开始和结束由对应 view 上报。
 * keyboardHeightChange 每次只推一次，没有结束标志，不在此列。
 */
static bool IsContinuousSyncEvent(const std::string &eventName) {
    return eventName == "touchMove" || eventName == "scroll" || eventName == "pan" || eventName == "pinch" ||
           eventName == "longPress";
}

// 耗时统计：不是连续同步事件时不读时钟，事件之外不产生开销。
static std::chrono::steady_clock::time_point MetricsNow(bool enabled) {
    return enabled ? std::chrono::steady_clock::now() : std::chrono::steady_clock::time_point{};
}

static double ElapsedMs(std::chrono::steady_clock::time_point from, std::chrono::steady_clock::time_point to) {
    return std::chrono::duration<double, std::milli>(to - from).count();
}

/**
 * 输入时间戳到当前的延迟（毫秒）。事件时间戳与 steady_clock 同为 CLOCK_MONOTONIC。
 * @return 无时间戳时返回负数
 */
static double InputLatencyMs(const KRAnyValue &res) {
    if (!res) {
        return -1;
    }
    const auto timestamp = res->opt(u"timestamp");
    if (!timestamp) {
        return -1;
    }
    const double nowMs = std::chrono::duration<double, std::milli>(
                             std::chrono::steady_clock::now().time_since_epoch()).count();
    return nowMs - timestamp->toDouble();
}

/**
 * 是否为同步调用Mask
 */
static constexpr int kSyncCallbackMask = 1;
/**
 * callback是否为keep alive Mask
 */
static constexpr int kCallbackKeepAliveMask = 2;

/** 任务在context线程中异步执行 */
static void PerformTaskOnContextQueue(int delayMs, const KRSchedulerTask &task) {
    KRContextScheduler::ScheduleTask(delayMs, task);
}

KRRenderCore::KRRenderCore(std::weak_ptr<IKRRenderView> renderView, std::shared_ptr<KRRenderContextParams> context)
    : ICallNativeCallback() {
    renderView_ = renderView;
    context_ = context;
    defaultNullValue_ = KRRenderValue::Make();
    uiScheduler_ = std::make_shared<KRUIScheduler>(this);
    contextHandler_ = IKRRenderNativeContextHandler::CreateContextHandler(context);
    // 注册kotlin call native回调（走onCallNative接口）
    contextHandler_->RegisterCallNative(this);
    contextHandler_->Init(context_);
    renderLayerHandler_ = kuikly::RenderLayerFactory::CreateHandler(renderView, context, uiScheduler_);
}

bool KRRenderCore::IsSyncCallback(const KRAnyValue &params) {
    auto is_sync_call_int = params->toInt();
    // == kSyncCallbackMask: 表示 callback 是同步，不 keep alive
    // == (kSyncCallbackMask + kCallbackKeepAliveMask): 表示 callback 是同步，keep alive
    return (is_sync_call_int == kSyncCallbackMask) ||
           (is_sync_call_int == (kSyncCallbackMask + kCallbackKeepAliveMask));
}

bool KRRenderCore::IsCallbackKeepAlive(const KRAnyValue &params) {
    auto is_sync_call_int = params->toInt();
    // == kCallbackKeepAliveMask: callback 是 keep alive
    // == (kSyncCallbackMask + kCallbackKeepAliveMask): callback 是 keep alive 并且是同步 callback
    return (is_sync_call_int == kCallbackKeepAliveMask) ||
           (is_sync_call_int == (kSyncCallbackMask + kCallbackKeepAliveMask));
}

void KRRenderCore::DidInit() {
    // createInstance to kotlin
    auto sync = context_->ExecuteMode()->IsContextSyncInit();
    KRContextScheduler::DirectRunOnMainThread(sync, [strongSelf = shared_from_this(), sync] {
        auto page_name = strongSelf->context_->PageNameValue();
        // arg2 keeps the original pageData; arg3 carries the parsed object.
        auto page_data = strongSelf->context_->RemovePageData();
        auto parsed_page_data = strongSelf->context_->RemoveParsedPageData();
        auto prepared_page_data =
            kuikly::features::PreparePageDataForKotlin(parsed_page_data, strongSelf->renderLayerHandler_);
        if (prepared_page_data.jsonValue() != parsed_page_data.jsonValue()) {
            // A feature rewrote pageData; arg2 must carry the same content as arg3.
            page_data = prepared_page_data;
            parsed_page_data = std::move(prepared_page_data);
        }
        auto null_arg = strongSelf->defaultNullValue_;
        strongSelf->notifyInitState(KRInitState::kStateInitContextStart);
        strongSelf->contextHandler_->InitContext();
        strongSelf->notifyInitState(KRInitState::kStateInitContextFinish);
        strongSelf->notifyInitState(KRInitState::kStateCreateInstanceStart);
        strongSelf->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodCreateInstance, page_name, page_data,
                                     parsed_page_data, null_arg, null_arg);
        strongSelf->uiScheduler_->PerformSyncMainQueueTasksBlockIfNeed(sync);
        strongSelf->notifyInitState(KRInitState::kStateCreateInstanceFinish);
    });
    uiScheduler_->PerformMainThreadTaskWaitToSyncBlockIfNeed();
}

// kt通信
void KRRenderCore::SendEvent(std::string event_name, const std::string &json_data) {
    bool needSync = false;
    if (auto rv = renderView_.lock()) {
        needSync = rv->syncSendEvent(event_name);
    }
    SendEvent(std::move(event_name), json_data, needSync);
}

void KRRenderCore::SendEvent(std::string event_name, const std::string &json_data, bool need_sync) {
    // 历史字符串接口保持字符串下发：这里若解析成 Map 再建 KRJSON，key 顺序会变成
    // unordered_map 的顺序，Kotlin 侧拿到的 JSONObject 顺序与原始文本不再一致。
    // Kotlin 的 PagerManager 同时接受 JSON 字符串与结构化 JSONObject。
    SendEvent(std::move(event_name), KRRenderValue::Make(kuikly::util::UTF8ToUTF16(json_data)), need_sync);
}

void KRRenderCore::SendEvent(std::string event_name, const KRAnyValue &data) {
    bool needSync = false;
    if (auto rv = renderView_.lock()) {
        needSync = rv->syncSendEvent(event_name);
    }
    SendEvent(std::move(event_name), data, needSync);
}

void KRRenderCore::SendEvent(std::string event_name, const KRAnyValue &data, bool need_sync) {
    SendEvent(KRRenderValue::Make(kuikly::util::AsciiToUTF16(event_name)), data, need_sync);
}

void KRRenderCore::SendEvent(const KRAnyValue &event, const KRAnyValue &data) {
    bool needSync = false;
    if (auto rv = renderView_.lock()) {
        needSync = rv->syncSendEvent(event ? event->toString() : std::string());
    }
    SendEvent(event, data, needSync);
}

void KRRenderCore::SendEvent(const KRAnyValue &event, const KRAnyValue &data, bool need_sync) {
    auto task = [self = shared_from_this(), need_sync, event, data] {
        // Map / Array 与字符串都直接复用各自的 KRJSON tagged word
        auto payload = data ? data : KRRenderValue::Make(KRRenderValue::Map{});
        auto nullValue = self->defaultNullValue_;
        self->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodUpdateInstance, event, payload,
                               nullValue, nullValue, nullValue);
        if (need_sync) {
            self->uiScheduler_->PerformSyncMainQueueTasksBlockIfNeed(true);
        }
    };

    KRContextScheduler::DirectRunOnMainThread(need_sync, task);
    if (need_sync) {
        uiScheduler_->PerformMainThreadTaskWaitToSyncBlockIfNeed();
    }
}

std::shared_ptr<IKRRenderViewExport> KRRenderCore::GetView(int tag) {
    return renderLayerHandler_->GetRenderView(tag);
}

std::shared_ptr<IKRRenderViewExport> KRRenderCore::GetView(ArkUI_NodeHandle handle) {
    if (auto handler = std::dynamic_pointer_cast<KRRenderLayerHandler>(renderLayerHandler_)) {
        return handler->GetRenderView(handle);
    }
    return nullptr;
}

void KRRenderCore::ForEachRenderView(
    const std::function<void(const std::shared_ptr<IKRRenderViewExport> &)> &callback) {
    if (renderLayerHandler_ == nullptr) {
        return;
    }
    renderLayerHandler_->ForEachRenderView(callback);
}

std::shared_ptr<IKRRenderModuleExport> KRRenderCore::GetModule(const std::string &module_name) {
    return renderLayerHandler_->GetModule(module_name);
}

std::shared_ptr<IKRRenderModuleExport> KRRenderCore::GetModuleOrCreate(const std::string &module_name) {
    return renderLayerHandler_->GetModuleOrCreate(module_name);
}

void KRRenderCore::WillDealloc(const std::string &instanceId) {
    contextHandler_->WillDestroy();
    renderLayerHandler_->WillDestroy();
    auto self = shared_from_this();
    std::string id = instanceId;
        PerformTaskOnContextQueue(0, [self, id] {
        auto nullValue = self->defaultNullValue_;
        self->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodDestroyInstance, nullValue, nullValue,
                               nullValue, nullValue, nullValue);
        self->contextHandler_->OnDestroy();
        self->uiScheduler_->AddTaskToMainQueueWithTask([self, id] {
            self->OnDestroy();
            KRRenderManager::GetInstance().DestroyRenderViewCallBack(id);
        });
    });
}

void KRRenderCore::OnDestroy() {
    renderLayerHandler_->OnDestroy();
}

void KRRenderCore::AddTaskToMainQueueWithTask(const KRSchedulerTask &task) {
    uiScheduler_->AddTaskToMainQueueWithTask(task);
}

/**
 * 执行任务当该主线程loop结束时
 */
void KRRenderCore::PerformTaskWhenMainThreadEnd(const KRSchedulerTask &task) {
    uiScheduler_->PerformTaskWhenDidEnd(task);
}

/**
 * 是否正在执行主线程任务中
 */
bool KRRenderCore::IsPerformMainTasking() {
    return uiScheduler_->IsPerformMainTasking();
}

KRAnyValue KRRenderCore::OnCallNative(const KuiklyRenderNativeMethod &method, KRAnyValue &arg0, KRAnyValue &arg1,
                                      KRAnyValue &arg2, KRAnyValue &arg3, KRAnyValue &arg4, KRAnyValue &arg5) {
    if (ShouldSyncCallMethod(method, arg5)) {  // 是否同步调用Native方法，如Module syncCall方法
        return PerformNativeCallback(method, arg1, arg2, arg3, arg4, arg5, true);
    } else {
        if (!uiScheduler_) {
            return defaultNullValue_;
        }
        std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
        uiScheduler_->AddTaskToMainQueueWithTask([weakSelf, method, arg1, arg2, arg3, arg4, arg5] {
            if (auto locked = weakSelf.lock()) {
                locked->PerformNativeCallback(method, arg1, arg2, arg3, arg4, arg5, false);
            }
        });
    }
    return defaultNullValue_;
}

// 判断事件是否需要同步调用
bool KRRenderCore::ShouldSyncCallMethod(const KuiklyRenderNativeMethod &method, KRAnyValue &arg5) {
    if (method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallModuleMethod) {
        return IsSyncCallback(arg5);
    }
    return method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCalculateRenderViewSize ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCreateShadow ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodRemoveShadow ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetShadowProp ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetShadowForView ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetTimeout ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallShadowMethod ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSyncFlushUI ||
           method == KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallTDFNativeMethod;
}

KRAnyValue KRRenderCore::PerformNativeCallback(const KuiklyRenderNativeMethod &method, const KRAnyValue &arg1,
                                               const KRAnyValue &arg2, const KRAnyValue &arg3, const KRAnyValue &arg4,
                                               const KRAnyValue &arg5, bool sync) {
    switch (method) {
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCreateRenderView: {
        renderLayerHandler_->CreateRenderView(arg1->toInt(), arg2->toAsciiString());
        break;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodRemoveRenderView: {
        renderLayerHandler_->RemoveRenderView(arg1->toInt());
        break;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodInsertSubRenderView: {
        renderLayerHandler_->InsertSubRenderView(arg1->toInt(), arg2->toInt(), arg3->toInt());
        break;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetViewProp: {
        bool isEvent = arg4->toInt() == 1;
        if (isEvent) {
            bool sync = IsSyncCallback(arg5);
            std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
            KRRenderCallback callback = [weakSelf, arg1, arg2, sync](KRAnyValue res) {
                auto fireEvent = [weakSelf, arg1, arg2, res](bool syncFlush) {
                    if (auto locked = weakSelf.lock()) {
                        locked->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodFireViewEvent, arg1, arg2,
                                                 res, locked->defaultNullValue_, locked->defaultNullValue_);
                        if (syncFlush) {
                            locked->uiScheduler_->PerformSyncMainQueueTasksBlockIfNeed(true);
                        }
                    }
                };
                if (!sync) {
                    KRContextScheduler::DirectRunOnMainThread(false, [fireEvent] { fireEvent(false); });
                    return;
                }
                // 同步连续事件从 Kotlin 回调开始，到同步 UI 提交结束。KRInputFirstGate 用这两个点判断本帧输入是否处理完。
                const bool continuous = IsContinuousSyncEvent(arg2->toAsciiString());
                if (continuous) {
                    KRInputFirstGate::GetInstance().OnInputBegin();
                }
                auto finishInput = [continuous, res](double lockWaitMs, double execMs) {
                    if (!continuous) {
                        return;
                    }
                    auto &gate = KRInputFirstGate::GetInstance();
                    if (gate.IsInSession()) {
                        gate.RecordInput(lockWaitMs, execMs, InputLatencyMs(res));
                    }
                    gate.OnInputDone();
                };
                const auto callStart = MetricsNow(continuous);
                double lockWaitMs = 0;
                double execMs = 0;
                const bool ranOnMain = KRContextScheduler::TryDirectRunOnMainThread(
                    KRThread::kDirectRunFastFailWindow,
                    [&fireEvent, &lockWaitMs, &execMs, callStart, continuous] {
                        const auto execStart = MetricsNow(continuous);
                        lockWaitMs = ElapsedMs(callStart, execStart);
                        fireEvent(true);
                        execMs = ElapsedMs(execStart, MetricsNow(continuous));
                    });
                if (!ranOnMain) {
                    KR_LOG_INFO << "DispatchAsync when run sync event";
                    // 没拿到锁，改成异步执行。输入要等这次异步执行完才算处理完，否则帧任务会在输入还没处理时被投递。
                    KRContextScheduler::ScheduleTask(0, [fireEvent, finishInput, callStart, continuous] {
                        const auto execStart = MetricsNow(continuous);
                        fireEvent(true);
                        finishInput(ElapsedMs(callStart, execStart), ElapsedMs(execStart, MetricsNow(continuous)));
                    });
                }
                if (KRContextScheduler::IsContextTaskLockHeldByCurrentThread()) {
                    // 嵌套进来时外层还拿着 context 任务锁 m_taskMutex。等这把锁释放后的下一轮主线程循环再执行 UI。
                    KRMainThread::RunOnMainThreadForNextLoop([weakSelf] {
                        if (auto locked = weakSelf.lock()) {
                            locked->uiScheduler_->PerformMainThreadTaskWaitToSyncBlockIfNeed();
                        }
                    });
                } else if (auto locked = weakSelf.lock()) {
                    locked->uiScheduler_->PerformMainThreadTaskWaitToSyncBlockIfNeed();
                }
                if (ranOnMain) {
                    finishInput(lockWaitMs, execMs);
                }
            };
            renderLayerHandler_->SetEvent(arg1->toInt(), arg2->toAsciiString(), callback);
            // 是否同步只在注册时由 core 持有。view 用它决定要不要向 KRInputFirstGate 上报这次连续事件。
            if (auto view = GetView(arg1->toInt())) {
                view->SetEventSync(arg2->toAsciiString(), sync);
            }
        } else {
            renderLayerHandler_->SetProp(arg1->toInt(), arg2->toAsciiString(), arg3);
        }
        break;
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetRenderViewFrame: {
        // 在 frame 入口处统一按像素取整：
        // 把 frame 视为 [left, top, right, bottom] 四条边界，分别将其 vp -> px 后用 std::round
        // 取到最近的整数像素，再换算回 vp；width/height 由对齐后的边界相减得到。
        // 这样可保证：
        //   1) 相邻节点（前一个的 right == 后一个的 left）对齐到同一物理像素，避免接缝/重叠；
        //   2) std::round 对负数也按"远离 0"四舍五入，行为与正数一致；
        //   3) 下游属性流直接使用已取整的 vp 值，无需再分散处理。
        const auto &config = context_->Config();
        // double 精度版本的对齐：全链路使用 double 计算，避免 float 累积误差（如 32vp -> 31.999996vp），
        // 仅在最终落 KRRect 时收敛为 float（整数像素在 float 下仍精确）。
        auto alignEdgeToPixel = [&config](double vp) {
            return config->Px2Vp(std::round(config->vp2px(vp)));
        };
        const double leftD = alignEdgeToPixel(arg2->toDouble());
        const double topD = alignEdgeToPixel(arg3->toDouble());
        const double rightD = alignEdgeToPixel(arg2->toDouble() + arg4->toDouble());
        const double bottomD = alignEdgeToPixel(arg3->toDouble() + arg5->toDouble());
        auto rect = KRRect((float)leftD, (float)topD, (float)(rightD - leftD), (float)(bottomD - topD));
        std::string rectData((const char *)&rect, sizeof(KRRect));
        auto value = KRRenderValue::Make(rectData);
        renderLayerHandler_->SetProp(arg1->toInt(), "frame", value);
        break;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCalculateRenderViewSize: {
        auto sizeStr = renderLayerHandler_->CalculateRenderViewSize(arg1->toInt(), arg2->toDouble(), arg3->toDouble());
        return KRRenderValue::Make(sizeStr);
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallViewMethod: {
        auto callbackId = arg4->toAsciiString();
        KRRenderCallback callback = nullptr;
        if (!callbackId.empty()) {
            std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
            callback = [weakSelf, arg4](KRAnyValue res) {
                if (auto locked = weakSelf.lock()) {
                    PerformTaskOnContextQueue(0, [weakSelf, arg4, res] {
                        if (auto locked = weakSelf.lock()) {
                            locked->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodFireCallback, arg4,
                                                     res, locked->defaultNullValue_, locked->defaultNullValue_,
                                                     locked->defaultNullValue_);
                        }
                    });
                }
            };
        }
        renderLayerHandler_->CallViewMethod(arg1->toInt(), arg2->toAsciiString(), arg3, callback);
        break;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallModuleMethod: {
        KRRenderCallback callback = nullptr;
        auto callback_keep_alive = false;
        // 优化：先检查 arg4 是否为 null，避免不必要的 toString() 字符串拷贝
        if (!arg4->isNull()) {
            auto callbackId = arg4->toAsciiString();
            if (!callbackId.empty()) {
                callback_keep_alive = IsCallbackKeepAlive(arg5);
                std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
                callback = [weakSelf, arg4](KRAnyValue res) {
                    if (auto locked = weakSelf.lock()) {
                        PerformTaskOnContextQueue(0, [weakSelf, arg4, res] {
                            if (auto locked = weakSelf.lock()) {
                                locked->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodFireCallback, arg4,
                                                         res, locked->defaultNullValue_, locked->defaultNullValue_,
                                                         locked->defaultNullValue_);
                            }
                        });
                    }
                };
            }
        }
        return renderLayerHandler_->CallModuleMethod(sync, arg1->toAsciiString(), arg2->toAsciiString(), arg3, callback,
                                                     callback_keep_alive);
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCreateShadow: {
        renderLayerHandler_->CreateShadow(arg1->toInt(), arg2->toAsciiString());
        return defaultNullValue_;
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodRemoveShadow: {
        renderLayerHandler_->RemoveShadow(arg1->toInt());
        return defaultNullValue_;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetShadowProp: {
        renderLayerHandler_->SetShadowProp(arg1->toInt(), arg2->toAsciiString(), arg3);
        return defaultNullValue_;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetShadowForView: {
        auto tag = arg1->toInt();
        auto shadow = renderLayerHandler_->Shadow(tag);
        if (!shadow) {
            return defaultNullValue_;
        }
        auto task = shadow->TaskToMainQueueWhenWillSetShadowToView();
        std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
        uiScheduler_->AddTaskToMainQueueWithTask([task, weakSelf, tag, shadow] {
            if (task) {
                task();
            }
            if (auto lock = weakSelf.lock()) {
                lock->renderLayerHandler_->SetShadow(tag, shadow);
            }
        });
        return defaultNullValue_;
    }
    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSetTimeout: {
        std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
        PerformTaskOnContextQueue(arg1->toInt() > 0 ? arg1->toInt() : 1, [weakSelf, arg2] {
            if (auto lock = weakSelf.lock()) {
                auto nullValue = lock->defaultNullValue_;
                lock->CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodFireCallback, arg2, nullValue,
                                       nullValue, nullValue, nullValue);
            }
        });
        break;
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallShadowMethod: {
        std::weak_ptr<KRRenderCore> weakSelf = shared_from_this();
        return renderLayerHandler_->CallShadowMethod(arg1->toInt(), arg2->toAsciiString(), arg3->toAsciiString());
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodFireFatalException: {
        KRRenderAdapterManager::GetInstance().OnFatalException(context_->InstanceIdValue(), arg1->toString());
        break;
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodSyncFlushUI: {
        uiScheduler_->PerformSyncMainQueueTasksBlockIfNeed(false);
        return defaultNullValue_;
    }

    case KuiklyRenderNativeMethod::KuiklyRenderNativeMethodCallTDFNativeMethod: {
        // to do
        break;
    }
    }
    return defaultNullValue_;
}

void KRRenderCore::WillPerformUITasksWithScheduler() {  // 运行在 context 线程
    // 去触发layout to kotlin
    // 同步主线程任务前，需要告诉kotlin侧 去 layoutIfNeed, 避免viewFrame设置时机和创建view时机不同步
    CallKotlinMethod(KuiklyRenderContextMethod::KuiklyRenderContextMethodLayoutView, defaultNullValue_, defaultNullValue_,
                     defaultNullValue_, defaultNullValue_, defaultNullValue_);
}

void KRRenderCore::CallKotlinMethod(const KuiklyRenderContextMethod &method, const KRAnyValue &arg1, const KRAnyValue &arg2,
                                    const KRAnyValue &arg3, const KRAnyValue &arg4, const KRAnyValue &arg5) {
    auto arg0 = context_->InstanceIdValue();
    contextHandler_->Call(method, arg0, arg1, arg2, arg3, arg4, arg5);
}

void KRRenderCore::notifyInitState(KRInitState state) {
    if (auto rootview = renderView_.lock()) {
        std::shared_ptr<KRRenderView> derivedPtr = std::dynamic_pointer_cast<KRRenderView>(rootview);
        if (derivedPtr) {
            derivedPtr->DispatchInitState(state);  //  向根View通知初始化事件
        }
    }
}
