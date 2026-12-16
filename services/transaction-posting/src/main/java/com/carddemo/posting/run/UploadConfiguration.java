package com.carddemo.posting.run;

import jakarta.servlet.MultipartConfigElement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

/** Spring's 1 MB upload default holds fewer than 3,000 daily transactions. */
@Configuration
class UploadConfiguration {

    @Bean
    MultipartConfigElement multipartConfigElement(@Value("${posting.upload.max-size:100MB}") DataSize maxSize) {
        MultipartConfigFactory factory = new MultipartConfigFactory();
        factory.setMaxFileSize(maxSize);
        factory.setMaxRequestSize(maxSize);
        return factory.createMultipartConfig();
    }
}
