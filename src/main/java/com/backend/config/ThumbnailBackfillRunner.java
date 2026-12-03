package com.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.backend.service.IndividualImageService;

/**
 * 起動時に、サムネイル未作成の既存画像についてサムネイルを生成する。
 * 起動を遅らせないよう別スレッドで実行し、作成済みの画像は対象外のため何度起動しても問題ない。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@ConditionalOnProperty(name = "app.db.initialization-enabled", havingValue = "true", matchIfMissing = true)
public class ThumbnailBackfillRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ThumbnailBackfillRunner.class);

    private final IndividualImageService individualImageService;

    public ThumbnailBackfillRunner(IndividualImageService individualImageService) {
        this.individualImageService = individualImageService;
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread worker = new Thread(this::backfill, "thumbnail-backfill");
        worker.setDaemon(true);
        worker.start();
    }

    private void backfill() {
        try {
            int generated = individualImageService.generateMissingThumbnails();
            if (generated > 0) {
                log.info("Generated {} thumbnail(s) for existing images.", generated);
            }
        } catch (RuntimeException e) {
            log.error("Thumbnail backfill failed.", e);
        }
    }
}
