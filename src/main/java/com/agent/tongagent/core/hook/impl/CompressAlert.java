package com.agent.tongagent.core.hook.impl;

import com.agent.tongagent.core.hook.adapter.CompressListenerAdapter;
import lombok.extern.slf4j.Slf4j;

//    继承钩子类,重写里面所需要的部分方法
@Slf4j
public class CompressAlert extends CompressListenerAdapter {
    @Override
    public void onStart() {
        log.info("开始压缩上下文!");
    }
    @Override
    public void OnDoing() {
        log.info("压缩上下文中.........");
    }

    @Override
    public  void onFinish() {
        log.info("压缩上下文结束!");
    }

    @Override
    public void onError(Exception e) {
        log.info("压缩失败!!!!");
    }
}
