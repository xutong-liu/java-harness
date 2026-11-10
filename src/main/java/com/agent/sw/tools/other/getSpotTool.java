package com.agent.sw.tools.other;

import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class getSpotTool {

    @AgentTool(toolName = "getSpots", description = "查询指定城市的推荐景点列表。用户问'有什么好玩的''推荐景点'时使用",biz = "对话助手",model = ExecutionMode.PARALLEL,permission = PermissionDecision.DENY)
    public String getSpots(
            @ToolParam(name = "city", value = "城市名称，如洛阳", required = true) String cityName
    )
    {
        // 先用写死的数据，后面换成查数据库
        if ("洛阳".equals(cityName)) {
            return "洛阳推荐景点：龙门石窟、白马寺、洛阳博物馆、洛邑古城、老君山、"
                 + "应天门、明堂天堂、隋唐洛阳城国家遗址公园";
        }
        return "暂无 " + cityName + " 的景点数据";
    }
}
