package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.LoggerFactory;

/** Captura concorrente, incluindo argumentos e causas, sem imprimir conteúdo sensível na falha. */
final class PostgresLogCapture implements AutoCloseable {

    private final List<ILoggingEvent> events = new CopyOnWriteArrayList<>();
    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final AppenderBase<ILoggingEvent> appender = new AppenderBase<>() {
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            events.add(event);
        }
    };

    PostgresLogCapture() {
        appender.start();
        attach();
    }

    void attach() {
        root.addAppender(appender);
    }

    List<ILoggingEvent> events() {
        return List.copyOf(events);
    }

    void assertNoSensitive(List<String> sensitive) {
        for (var event : events) {
            String raw = event.getFormattedMessage() + " " + event.getMessage() + " "
                    + java.util.Arrays.toString(event.getArgumentArray()) + " "
                    + event.getMDCPropertyMap() + " " + event.getKeyValuePairs() + " "
                    + (event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy()));
            for (int index = 0; index < sensitive.size(); index++) {
                String marker = sensitive.get(index);
                if (marker != null && !marker.isEmpty()) {
                    assertThat(raw.contains(marker)).withFailMessage(
                            "Canal %s expôs marcador sensível número %d (conteúdo omitido).",
                            event.getLoggerName(), index).isFalse();
                }
            }
        }
    }

    void writeChannelInventory(String scenario) throws IOException {
        Path output = Path.of("target/validation/f24/logging-" + scenario + ".txt");
        Files.createDirectories(output.getParent());
        StringBuilder summary = new StringBuilder("Cenário: ").append(scenario).append('\n');
        for (String category : List.of("org.hibernate", "org.hibernate.orm.jdbc.error",
                "org.hibernate.orm.jdbc.warn", "org.hibernate.orm.jdbc.batch", "org.hibernate.SQL",
                "org.hibernate.orm.jdbc.bind", "org.postgresql", "com.zaxxer.hikari", "org.springframework",
                "br.com.bossawebsolutions.bwserp.web.exception.Erros")) {
            var logger = (Logger) LoggerFactory.getLogger(category);
            long count = events.stream().filter(event -> event.getLoggerName().startsWith(category)).count();
            summary.append(category).append(" effectiveLevel=").append(logger.getEffectiveLevel())
                    .append(" events=").append(count).append('\n');
        }
        Files.writeString(output, summary);
    }

    @Override
    public void close() {
        root.detachAppender(appender);
        appender.stop();
    }
}
