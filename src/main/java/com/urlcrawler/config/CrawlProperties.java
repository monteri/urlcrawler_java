package com.urlcrawler.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "crawl")
@Data
public class CrawlProperties {
    private Storage storage = new Storage();
    private Timeout timeout = new Timeout();
    private MaxContentSize maxContentSize = new MaxContentSize();

    @Data
    public static class Storage {
        private String directory = "./crawl-content";
    }

    @Data
    public static class Timeout {
        private int seconds = 30;
    }

    @Data
    public static class MaxContentSize {
        private int mb = 10;
    }
}

