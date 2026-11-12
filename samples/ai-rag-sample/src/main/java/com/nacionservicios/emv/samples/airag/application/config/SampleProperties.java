package com.nacionservicios.emv.samples.airag.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app.sample")
public record SampleProperties(@DefaultValue("../../docs/adr") String docsDir) {}
