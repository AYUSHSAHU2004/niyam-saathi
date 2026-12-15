package com.niyamsaathi.orchestrator.rules;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class RulesConfig {

    @Bean
    RuleBook ruleBook(@Value("${rules.folder}") String folder) {
        return RuleBook.load(Path.of(folder));
    }
}
