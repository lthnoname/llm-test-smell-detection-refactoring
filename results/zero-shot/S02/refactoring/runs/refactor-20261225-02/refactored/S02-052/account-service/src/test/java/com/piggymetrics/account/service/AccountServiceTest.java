package com.piggymetrics.account.service;

import com.piggymetrics.account.client.AuthServiceClient;
import com.piggymetrics.account.client.StatisticsServiceClient;
import com.piggymetrics.account.domain.*;
import com.piggymetrics.account.repository.AccountRepository;
import org.junit.Before;
import org.junit.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.*;
import static org.mockito.MockitoAnnotations.initMocks;

public class AccountServiceTest {

	@InjectMocks
	private AccountServiceImpl accountService;

	@Mock
	private StatisticsServiceClient statisticsClient;

	@Mock
	private AuthServiceClient authClient;

	@Mock
	private AccountRepository repository;

	@Before
	public void setup() {
		initMocks(this);
	}

	@Test
	public void shouldFindByName() {

		final Account account = new Account();
		account.setName("test");

		when(accountService.findByName(account.getName())).thenReturn(account);
		Account found = accountService.findByName(account.getName());

		assertEquals(account, found);
	}

	@Test(expected = IllegalArgumentException.class)
	public void shouldFailWhenNameIsEmpty() {
		accountService.findByName("");
	}

	@Test
	public void shouldCreateAccountWithGivenUser() {

		User user = new User();
		user.setUsername("test");

		Account account = accountService.create(user);

		assertEquals("Account name", user.getUsername(), account.getName());
		assertEquals("Initial saving amount", 0, account.getSaving().getAmount().intValue());
		assertEquals("Default currency", Currency.getDefault(), account.getSaving().getCurrency());
		assertEquals("Initial interest", 0, account.getSaving().getInterest().intValue());
		assertEquals("Initial deposit setting", false, account.getSaving().getDeposit());
		assertEquals("Initial capitalization setting", false, account.getSaving().getCapitalization());
		assertNotNull("Last seen", account.getLastSeen());

		verify(authClient, times(1)).createUser(user);
		verify(repository, times(1)).save(account);
	}

	@Test
	public void shouldSaveChangesWhenUpdatedAccountGiven() {

		Item grocery = new Item();
		grocery.setTitle("Grocery");
		grocery.setAmount(new BigDecimal(10));
		grocery.setCurrency(Currency.USD);
		grocery.setPeriod(TimePeriod.DAY);
		grocery.setIcon("meal");

		Item salary = new Item();
		salary.setTitle("Salary");
		salary.setAmount(new BigDecimal(9100));
		salary.setCurrency(Currency.USD);
		salary.setPeriod(TimePeriod.MONTH);
		salary.setIcon("wallet");

		Saving saving = new Saving();
		saving.setAmount(new BigDecimal(1500));
		saving.setCurrency(Currency.USD);
		saving.setInterest(new BigDecimal("3.32"));
		saving.setDeposit(true);
		saving.setCapitalization(false);

		final Account update = new Account();
		update.setName("test");
		update.setNote("test note");
		update.setIncomes(Arrays.asList(salary));
		update.setExpenses(Arrays.asList(grocery));
		update.setSaving(saving);

		final Account account = new Account();

		when(accountService.findByName("test")).thenReturn(account);
		accountService.saveChanges("test", update);

		assertEquals("Account note", update.getNote(), account.getNote());
		assertNotNull("Last seen", account.getLastSeen());

		assertEquals("Saving amount", update.getSaving().getAmount(), account.getSaving().getAmount());
		assertEquals("Saving currency", update.getSaving().getCurrency(), account.getSaving().getCurrency());
		assertEquals("Saving interest", update.getSaving().getInterest(), account.getSaving().getInterest());
		assertEquals("Saving deposit setting", update.getSaving().getDeposit(), account.getSaving().getDeposit());
		assertEquals("Saving capitalization setting", update.getSaving().getCapitalization(), account.getSaving().getCapitalization());

		assertEquals("Expense count", update.getExpenses().size(), account.getExpenses().size());
		assertEquals("Income count", update.getIncomes().size(), account.getIncomes().size());

		assertEquals("Expense title", update.getExpenses().get(0).getTitle(), account.getExpenses().get(0).getTitle());
		assertEquals("Expense amount comparison", 0, update.getExpenses().get(0).getAmount().compareTo(account.getExpenses().get(0).getAmount()));
		assertEquals("Expense currency", update.getExpenses().get(0).getCurrency(), account.getExpenses().get(0).getCurrency());
		assertEquals("Expense period", update.getExpenses().get(0).getPeriod(), account.getExpenses().get(0).getPeriod());
		assertEquals("Expense icon", update.getExpenses().get(0).getIcon(), account.getExpenses().get(0).getIcon());
		
		assertEquals("Income title", update.getIncomes().get(0).getTitle(), account.getIncomes().get(0).getTitle());
		assertEquals("Income amount comparison", 0, update.getIncomes().get(0).getAmount().compareTo(account.getIncomes().get(0).getAmount()));
		assertEquals("Income currency", update.getIncomes().get(0).getCurrency(), account.getIncomes().get(0).getCurrency());
		assertEquals("Income period", update.getIncomes().get(0).getPeriod(), account.getIncomes().get(0).getPeriod());
		assertEquals("Income icon", update.getIncomes().get(0).getIcon(), account.getIncomes().get(0).getIcon());
		
		verify(repository, times(1)).save(account);
		verify(statisticsClient, times(1)).updateStatistics("test", account);
	}

	@Test(expected = IllegalArgumentException.class)
	public void shouldFailWhenNoAccountsExistedWithGivenName() {
		final Account update = new Account();
		update.setIncomes(Arrays.asList(new Item()));
		update.setExpenses(Arrays.asList(new Item()));

		when(accountService.findByName("test")).thenReturn(null);
		accountService.saveChanges("test", update);
	}
}
