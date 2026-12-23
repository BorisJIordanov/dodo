package com.dodo.website;

import java.util.Currency;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param currency what every sum in this installation is in */
@ConfigurationProperties("dodo.website")
public record WebsiteProperties(Currency currency) {
}
