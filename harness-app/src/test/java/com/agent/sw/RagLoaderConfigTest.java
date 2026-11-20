package com.agent.sw;

import com.agent.sw.rag.config.RagLoaderConfig;
import com.agent.sw.rag.ingest.RagKnowledgeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Path;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class RagLoaderConfigTest {

    private final RagKnowledgeService knowledgeService = mock(RagKnowledgeService.class);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(RagLoaderConfig.class)
            .withBean(RagKnowledgeService.class, () -> knowledgeService);

    @Test
    void loadsConfiguredFilesWhenEnabled(@TempDir Path directory) {
        Path guide = directory.resolve("产品说明书.pdf");
        Path faq = directory.resolve("常见问题.docx");

        runner.withPropertyValues(
                "rag.load=true",
                "rag.source-files[0]=" + guide,
                "rag.source-files[1]=" + faq
        ).run(context -> {
            context.getBean(CommandLineRunner.class).run();
            verify(knowledgeService).ingest(new FileSystemResource(guide), "产品说明书.pdf");
            verify(knowledgeService).ingest(new FileSystemResource(faq), "常见问题.docx");
        });
    }

    @Test
    void skipsConfiguredFilesByDefault() {
        runner.withPropertyValues("rag.source-files[0]=guide.pdf").run(context -> {
            context.getBean(CommandLineRunner.class).run();
            verifyNoInteractions(knowledgeService);
        });
    }

    @Test
    void skipsLoadingWhenFileListIsAbsent() {
        runner.withPropertyValues("rag.load=true").run(context -> {
            context.getBean(CommandLineRunner.class).run();
            verifyNoInteractions(knowledgeService);
        });
    }
}
