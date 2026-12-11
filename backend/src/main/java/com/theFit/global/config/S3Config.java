package com.theFit.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
public class S3Config {

    @Bean(destroyMethod = "close")
    public S3Presigner s3Presigner(

            @Value("${app.storage.s3.region}")
            String region,

            @Value("${app.storage.s3.profile}")
            String profile

    ) {

        S3Presigner.Builder builder =
                S3Presigner.builder()
                        .region(Region.of(region));

        if (profile != null && !profile.isBlank()) {

            builder.credentialsProvider(
                    ProfileCredentialsProvider.create(profile)
            );

        } else {

            builder.credentialsProvider(
                    DefaultCredentialsProvider.builder().build()
            );
        }

        return builder.build();
    }
}