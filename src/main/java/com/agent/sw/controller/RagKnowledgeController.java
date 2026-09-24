package com.agent.sw.controller;

import com.agent.sw.service.RagKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Slf4j
public class RagKnowledgeController {
    @Autowired
    private RagKnowledgeService  ragKnowledgeService;

}
