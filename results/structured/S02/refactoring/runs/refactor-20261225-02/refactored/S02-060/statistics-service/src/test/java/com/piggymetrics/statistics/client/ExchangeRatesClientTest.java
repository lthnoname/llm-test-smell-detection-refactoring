package com.piggymetrics.statistics.client;

import com.piggymetrics.statistics.domain.Currency;
import com.piggymetrics.statistics.domain.ExchangeRatesContainer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import java.time.LocalDate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(SpringRunner.class)
@SpringBootTest
public class ExchangeRatesClientTest {

	@Autowired
	private ExchangeRatesClient client;

	@Test
	public void shouldRetrieveExchangeRates() {

		ExchangeRatesContainer container = client.getRates(Currency.getBase());

		assertEquals("Rates date should match today", container.getDate(), LocalDate.now());
		assertEquals("Base currency should match", container.getBase(), Currency.getBase());

		assertNotNull("Rates should be present", container.getRates());
		assertNotNull("USD rate should be present", container.getRates().get(Currency.USD.name()));
		assertNotNull("EUR rate should be present", container.getRates().get(Currency.EUR.name()));
		assertNotNull("RUB rate should be present", container.getRates().get(Currency.RUB.name()));
	}

	@Test
	public void shouldRetrieveExchangeRatesForSpecifiedCurrency() {

		Currency requestedCurrency = Currency.EUR;
		ExchangeRatesContainer container = client.getRates(Currency.getBase());

		assertEquals("Rates date should match today", container.getDate(), LocalDate.now());
		assertEquals("Base currency should match", container.getBase(), Currency.getBase());

		assertNotNull("Rates should be present", container.getRates());
		assertNotNull("Requested currency rate should be present", container.getRates().get(requestedCurrency.name()));
	}
}