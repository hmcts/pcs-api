package uk.gov.hmcts.reform.pcs.config;

import io.pebbletemplates.pebble.PebbleEngine;
import io.pebbletemplates.pebble.loader.ClasspathLoader;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import uk.gov.hmcts.reform.pcs.ccd.config.PebbleFiltersExtension;
import uk.gov.hmcts.reform.pcs.notify.pebble.EmailMarkDownEscapingStrategy;
import uk.gov.hmcts.reform.pcs.notify.pebble.EmailPebbleFiltersExtension;

@Configuration
public class PebbleConfiguration {

    @Bean
    @Primary
    public PebbleEngine pebbleEngine() {
        ClasspathLoader loader = new ClasspathLoader();
        loader.setPrefix("templates/");
        loader.setSuffix(".peb");
        return new PebbleEngine.Builder()
            .loader(loader)
            .extension(new PebbleFiltersExtension())
            .build();
    }

    @Bean
    public PebbleEngine emailPebbleEngine() {
        ClasspathLoader loader = new ClasspathLoader();
        loader.setPrefix("templates/");
        loader.setSuffix(".peb");
        return new PebbleEngine.Builder()
            .newLineTrimming(false)
            .loader(loader)
            .addEscapingStrategy("email-markdown", new EmailMarkDownEscapingStrategy())
            .defaultEscapingStrategy("email-markdown")
            .extension(new EmailPebbleFiltersExtension())
            .build();
    }

}
