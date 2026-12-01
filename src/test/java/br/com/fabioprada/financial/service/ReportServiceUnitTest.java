package br.com.fabioprada.financial.service;

import br.com.fabioprada.financial.dto.ReportResponseDTO;
import br.com.fabioprada.financial.model.Category;
import br.com.fabioprada.financial.model.Transaction;
import br.com.fabioprada.financial.model.TransactionType;
import br.com.fabioprada.financial.model.User;
import br.com.fabioprada.financial.repository.CategoryRepository;
import br.com.fabioprada.financial.repository.MonthlyPlanningRepository;
import br.com.fabioprada.financial.repository.TransactionRepository;
import br.com.fabioprada.financial.security.UserContextService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ReportServiceUnitTest {

    private TransactionRepository transactionRepository;
    private MonthlyPlanningRepository monthlyPlanningRepository;
    private CategoryRepository categoryRepository;
    private UserContextService userContextService;
    private ReportService reportService;
    private User user;

    @BeforeEach
    void setUp() {
        transactionRepository = Mockito.mock(TransactionRepository.class);
        monthlyPlanningRepository = Mockito.mock(MonthlyPlanningRepository.class);
        categoryRepository = Mockito.mock(CategoryRepository.class);
        userContextService = Mockito.mock(UserContextService.class);
        reportService = new ReportService(
                transactionRepository,
                monthlyPlanningRepository,
                categoryRepository,
                userContextService
        );

        user = new User();
        user.setId(1L);
        Mockito.when(userContextService.getCurrentUserOrThrow()).thenReturn(user);
        Mockito.when(monthlyPlanningRepository.findByYearAndMonthAndUserId(2026, 12, 1L))
                .thenReturn(Collections.emptyList());
    }

    @Test
    void generateReportExcludesInvestmentExpensesAndTransfersFromTotalsAndTrends() {
        Category foodCategory = new Category();
        foodCategory.setId(10L);
        foodCategory.setName("Alimentação");

        Category investmentCategory = new Category();
        investmentCategory.setId(20L);
        investmentCategory.setName("Investimentos");

        Transaction salary = new Transaction();
        salary.setTransactionType(TransactionType.INCOME);
        salary.setAmount(new BigDecimal("5000.00"));
        salary.setCreationDate(LocalDate.of(2026, 12, 5));

        Transaction groceries = new Transaction();
        groceries.setTransactionType(TransactionType.EXPENSE);
        groceries.setAmount(new BigDecimal("400.00"));
        groceries.setCategory(foodCategory);
        groceries.setCreationDate(LocalDate.of(2026, 12, 10));

        Transaction investmentAsExpense = new Transaction();
        investmentAsExpense.setTransactionType(TransactionType.EXPENSE);
        investmentAsExpense.setAmount(new BigDecimal("1000.00"));
        investmentAsExpense.setCategory(investmentCategory);
        investmentAsExpense.setCreationDate(LocalDate.of(2026, 12, 12));

        Transaction investmentAsTransfer = new Transaction();
        investmentAsTransfer.setTransactionType(TransactionType.TRANSFER);
        investmentAsTransfer.setAmount(new BigDecimal("500.00"));
        investmentAsTransfer.setCategory(investmentCategory);
        investmentAsTransfer.setCreationDate(LocalDate.of(2026, 12, 15));

        Mockito.when(transactionRepository.findByDateRangeAndUserId(
                LocalDate.of(2026, 7, 1),
                LocalDate.of(2026, 12, 31),
                1L
        )).thenReturn(List.of(salary, groceries, investmentAsExpense, investmentAsTransfer));

        Mockito.when(categoryRepository.findAllByUserId(1L))
                .thenReturn(List.of(foodCategory, investmentCategory));

        ReportResponseDTO report = reportService.generateReport(12, 2026);

        assertNotNull(report);
        assertEquals(new BigDecimal("5000.00"), report.getTotalIncome());
        assertEquals(new BigDecimal("400.00"), report.getTotalExpense());

        ReportResponseDTO.MonthlyTrendDTO decTrend = report.getMonthlyTrends().get(report.getMonthlyTrends().size() - 1);
        assertEquals("12/2026", decTrend.getMonthName());
        assertEquals(new BigDecimal("5000.00"), decTrend.getIncome());
        assertEquals(new BigDecimal("400.00"), decTrend.getExpense());

        ReportResponseDTO.CategoryReportDTO investmentReport = report.getCategoryReports().stream()
                .filter(c -> "Investimentos".equals(c.getCategoryName()))
                .findFirst()
                .orElseThrow();
        assertEquals(new BigDecimal("1500.00"), investmentReport.getSpentAmount());
        assertEquals(BigDecimal.ZERO, investmentReport.getExpenseAmount());
    }
}
