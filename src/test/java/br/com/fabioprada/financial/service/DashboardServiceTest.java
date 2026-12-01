package br.com.fabioprada.financial.service;

import br.com.fabioprada.financial.dto.MonthSummaryDTO;
import br.com.fabioprada.financial.model.Category;
import br.com.fabioprada.financial.model.Transaction;
import br.com.fabioprada.financial.model.TransactionType;
import br.com.fabioprada.financial.model.User;
import br.com.fabioprada.financial.repository.MonthlyPlanningRepository;
import br.com.fabioprada.financial.repository.TransactionRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class DashboardServiceTest {

    private TransactionRepository transactionRepository;
    private MonthlyPlanningRepository monthlyPlanningRepository;
    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        transactionRepository = Mockito.mock(TransactionRepository.class);
        monthlyPlanningRepository = Mockito.mock(MonthlyPlanningRepository.class);
        dashboardService = new DashboardService(transactionRepository, monthlyPlanningRepository);

        User user = new User();
        user.setId(1L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getMonthlySummariesExcludesInvestmentExpensesFromTotalSpent() {
        LocalDate today = LocalDate.now();
        YearMonth currentMonth = YearMonth.from(today);
        LocalDate startDate = currentMonth.minusMonths(2).atDay(1);
        LocalDate endDate = currentMonth.plusMonths(1).atEndOfMonth();

        Category foodCategory = new Category();
        foodCategory.setId(10L);
        foodCategory.setName("Alimentação");

        Category investmentCategory = new Category();
        investmentCategory.setId(20L);
        investmentCategory.setName("Investimentos");

        Transaction income = new Transaction();
        income.setTransactionType(TransactionType.INCOME);
        income.setAmount(new BigDecimal("4000.00"));
        income.setCreationDate(today);

        Transaction foodExpense = new Transaction();
        foodExpense.setTransactionType(TransactionType.EXPENSE);
        foodExpense.setAmount(new BigDecimal("350.00"));
        foodExpense.setCategory(foodCategory);
        foodExpense.setCreationDate(today);

        Transaction investmentExpense = new Transaction();
        investmentExpense.setTransactionType(TransactionType.EXPENSE);
        investmentExpense.setAmount(new BigDecimal("1200.00"));
        investmentExpense.setCategory(investmentCategory);
        investmentExpense.setCreationDate(today);

        Transaction investmentTransfer = new Transaction();
        investmentTransfer.setTransactionType(TransactionType.TRANSFER);
        investmentTransfer.setAmount(new BigDecimal("500.00"));
        investmentTransfer.setCategory(investmentCategory);
        investmentTransfer.setCreationDate(today);

        Mockito.when(transactionRepository.findByDateRangeAndUserId(startDate, endDate, 1L))
                .thenReturn(List.of(income, foodExpense, investmentExpense, investmentTransfer));
        Mockito.when(monthlyPlanningRepository.findByYearAndMonthAndUserId(
                Mockito.anyInt(), Mockito.anyInt(), Mockito.eq(1L)))
                .thenReturn(Collections.emptyList());

        Map<String, MonthSummaryDTO> summaries = dashboardService.getMonthlySummaries();
        MonthSummaryDTO current = summaries.get("current");

        assertNotNull(current);
        assertEquals(new BigDecimal("4000.00"), current.getTotalIncome());
        assertEquals(new BigDecimal("350.00"), current.getTotalSpent());
    }
}
