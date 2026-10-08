package com.agent.sw.mapper;

import com.agent.sw.core.model.LlmConfig;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface LlmConfigMapper {

    /* 按业务+槽位查；biz 传空串则查全局 */
    LlmConfig select(@Param("biz") String biz, @Param("slot") String slot);

    /* 查某个槽位下的全部配置 */
    List<LlmConfig> selectBySlot(@Param("slot") String slot);

    /* 查全部配置 */
    List<LlmConfig> selectAll();

    int insert(@Param("cfg") LlmConfig cfg);

    int delete(@Param("biz") String biz, @Param("slot") String slot);
}
