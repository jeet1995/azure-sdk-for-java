// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.

package com.azure.cosmos.benchmark;

import com.azure.core.credential.AccessToken;
import com.azure.core.credential.TokenCredential;
import com.azure.core.credential.TokenRequestContext;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Test(singleThreaded = true)
public class TokenSizeLoggingTest {
    private final Logger logger = (Logger) LogManager.getLogger(TenantWorkloadConfig.class);
    private final List<String> messages = new ArrayList<>();
    private Level originalLevel;
    private AbstractAppender appender;
    private TenantWorkloadConfig config;

    @BeforeMethod(alwaysRun = true)
    public void setUp() {
        config = new TenantWorkloadConfig();
        config.setId("token-size-test");
        messages.clear();
        originalLevel = logger.getLevel();
        appender = new AbstractAppender("TokenSizeLoggingTest", null, null, false, Property.EMPTY_ARRAY) {
            @Override
            public void append(LogEvent event) {
                messages.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.INFO);
    }

    @AfterMethod(alwaysRun = true)
    public void tearDown() {
        logger.removeAppender(appender);
        appender.stop();
        logger.setLevel(originalLevel);
    }

    @DataProvider
    public Object[][] tokenSizes() {
        char[] token = new char[4064];
        Arrays.fill(token, 'a');
        String belowFourKiB = new String(token);
        return new Object[][] {
            {belowFourKiB, 4064, 4095},
            {belowFourKiB + "a", 4065, 4096},
            {belowFourKiB + "aa", 4066, 4097},
            {"a+/= \u00e9", 7, 48}
        };
    }

    @Test(groups = {"unit"}, dataProvider = "tokenSizes")
    public void reportsEncodedByteCountsWithoutExposingTokens(String value, int tokenBytes, int headerBytes) {
        AccessToken token = new AccessToken(value, OffsetDateTime.now().plusHours(1));
        TokenRequestContext context = new TokenRequestContext().addScopes("https://cosmos.azure.com/.default");
        TokenCredential credential = config.withTokenSizeLogging(request -> {
            assertThat(request).isSameAs(context);
            return Mono.just(token);
        });

        assertThat(credential.getToken(context).block(Duration.ofSeconds(5))).isSameAs(token);
        assertThat(messages).containsExactly("AAD token sizes for tenant token-size-test: tokenBytes="
            + tokenBytes + ", authorizationHeaderValueBytes=" + headerBytes);
        assertThat(messages.get(0)).doesNotContain(value);
    }

    @Test(groups = {"unit"})
    public void preservesTokenRefreshAndRequestContext() {
        AccessToken first = new AccessToken("first.token.value", OffsetDateTime.now().plusHours(1));
        AccessToken refreshed = new AccessToken("refreshed.token.value", OffsetDateTime.now().plusHours(2));
        AtomicInteger acquisitions = new AtomicInteger();
        TokenRequestContext context = new TokenRequestContext().addScopes("https://account.documents.azure.com/.default");
        TokenCredential credential = config.withTokenSizeLogging(request -> {
            assertThat(request).isSameAs(context);
            return Mono.defer(() -> Mono.just(acquisitions.getAndIncrement() == 0 ? first : refreshed));
        });

        assertThat(credential.getToken(context).block(Duration.ofSeconds(5))).isSameAs(first);
        assertThat(credential.getToken(context).block(Duration.ofSeconds(5))).isSameAs(refreshed);
        assertThat(acquisitions.get()).isEqualTo(2);
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0)).contains("tokenBytes=17, authorizationHeaderValueBytes=48");
        assertThat(messages.get(1)).contains("tokenBytes=21, authorizationHeaderValueBytes=52");
    }

    @Test(groups = {"unit"})
    public void propagatesAuthenticationErrorsWithoutLoggingASize() {
        IllegalStateException failure = new IllegalStateException("Managed identity unavailable");
        TokenCredential credential = config.withTokenSizeLogging(request -> Mono.error(failure));

        assertThatThrownBy(() -> credential.getToken(new TokenRequestContext()).block(Duration.ofSeconds(5)))
            .isSameAs(failure);
        assertThat(messages).isEmpty();
    }

    @Test(groups = {"unit"})
    public void preservesTokenWhenInfoLoggingIsDisabled() {
        logger.setLevel(Level.WARN);
        AccessToken token = new AccessToken("unchanged.token.value", OffsetDateTime.now().plusHours(1));
        TokenCredential credential = config.withTokenSizeLogging(request -> Mono.just(token));

        assertThat(credential.getToken(new TokenRequestContext()).block(Duration.ofSeconds(5))).isSameAs(token);
        assertThat(messages).isEmpty();
    }
}
