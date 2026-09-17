package com.agent.tongagent.core.hook.listener;

public interface CompressListener{
//    某事件开始的钩子
    void onStart();
//    某事件执行中的钩子
    void OnDoing();
//    某事件结束的钩子
    void onFinish();
//    某事件失败的钩子
    void onError(Exception e);
}
