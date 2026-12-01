package br.com.fabioprada.financial.service;

import br.com.fabioprada.financial.dto.ReportResponseDTO;
import br.com.fabioprada.financial.model.Category;
import br.com.fabioprada.financial.model.MonthlyPlanning;
import br.com.fabioprada.financial.model.Transaction;
import br.com.fabioprada.financial.model.TransactionType;
import br.com.fabioprada.financial.model.User;
import br.com.fabioprada.financial.repository.CategoryRepository;
import br.com.fabioprada.financial.repository.MonthlyPlanningRepository;
import br.com.fabioprada.financial.repository.TransactionRepository;
import br.com.fabioprada.financial.security.UserContextService;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ReportService {

    private final TransactionRepository transactionRepository;
    private final MonthlyPlanningRepository monthlyPlanningRepository;
    private final CategoryRepository categoryRepository;
    private final UserContextService userContextService;

    public ReportService(TransactionRepository transactionRepository,
                         MonthlyPlanningRepository monthlyPlanningRepository,
                         CategoryRepository categoryRepository,
                         UserContextService userContextService) {
        this.transactionRepository = transactionRepository;
        this.monthlyPlanningRepository = monthlyPlanningRepository;
        this.categoryRepository = categoryRepository;
        this.userContextService = userContextService;
    }

    public ReportResponseDTO generateReport(int month, int year) {
        User user = userContextService.getCurrentUserOrThrow();
        Long userId = user.getId();

        LocalDate baseDate = LocalDate.of(year, month, 1);
        LocalDate earliestDate = baseDate.minusMonths(5);
        LocalDate latestDate = baseDate.withDayOfMonth(baseDate.lengthOfMonth());

        List<Transaction> allRangeTx = transactionRepository.findByDateRangeAndUserId(earliestDate, latestDate, userId);
        Map<YearMonth, List<Transaction>> txByMonth = allRangeTx.stream()
                .collect(Collectors.groupingBy(t -> YearMonth.from(t.getCreationDate())));

        List<Transaction> currentMonthTx = txByMonth.getOrDefault(YearMonth.of(year, month), Collections.emptyList());

        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;
        Map<Long, BigDecimal> categoryExpensesOnly = new HashMap<>();
        Map<Long, BigDecimal> categorySpentTotal = new HashMap<>();

        for (Transaction t : currentMonthTx) {
            BigDecimal amt = t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO;
            boolean isInvestment = t.getCategory() != null && t.getCategory().isInvestment();
            if (t.getTransactionType() == TransactionType.INCOME) {
                totalIncome = totalIncome.add(amt);
            } else if (t.getTransactionType() == TransactionType.EXPENSE) {
                if (!isInvestment) {
                    totalExpense = totalExpense.add(amt);
                    if (t.getCategory() != null) {
                        Long catId = t.getCategory().getId();
                        categoryExpensesOnly.put(catId, categoryExpensesOnly.getOrDefault(catId, BigDecimal.ZERO).add(amt));
                    }
                }
            }

            if (t.getCategory() != null && (t.getTransactionType() == TransactionType.EXPENSE || t.getTransactionType() == TransactionType.TRANSFER)) {
                Long catId = t.getCategory().getId();
                categorySpentTotal.put(catId, categorySpentTotal.getOrDefault(catId, BigDecimal.ZERO).add(amt));
            }
        }

        List<MonthlyPlanning> plannings = monthlyPlanningRepository.findByYearAndMonthAndUserId(year, month, userId);
        Map<Long, BigDecimal> categoryPlans = new HashMap<>();
        for (MonthlyPlanning mp : plannings) {
            if (mp.getCategory() != null) {
                categoryPlans.put(mp.getCategory().getId(), mp.getPlannedValue() != null ? mp.getPlannedValue() : BigDecimal.ZERO);
            }
        }

        List<Category> allCategories = categoryRepository.findAllByUserId(userId);
        List<ReportResponseDTO.CategoryReportDTO> categoryReports = new ArrayList<>();

        for (Category cat : allCategories) {
            BigDecimal spent = categorySpentTotal.getOrDefault(cat.getId(), BigDecimal.ZERO);
            BigDecimal expenseOnly = categoryExpensesOnly.getOrDefault(cat.getId(), BigDecimal.ZERO);
            BigDecimal planned = categoryPlans.getOrDefault(cat.getId(), BigDecimal.ZERO);

            if (spent.compareTo(BigDecimal.ZERO) == 0 && planned.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }

            BigDecimal sumPast = BigDecimal.ZERO;
            int countPast = 0;
            LocalDate currentRef = LocalDate.of(year, month, 1);

            for (int i = 1; i <= 3; i++) {
                LocalDate pastRef = currentRef.minusMonths(i);
                List<Transaction> pastTx = txByMonth.getOrDefault(YearMonth.from(pastRef), Collections.emptyList());
                BigDecimal spentPastMonth = BigDecimal.ZERO;
                for (Transaction t : pastTx) {
                    if (t.getCategory() != null && t.getCategory().getId().equals(cat.getId()) &&
                        (t.getTransactionType() == TransactionType.EXPENSE || t.getTransactionType() == TransactionType.TRANSFER)) {
                        spentPastMonth = spentPastMonth.add(t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO);
                    }
                }
                if (spentPastMonth.compareTo(BigDecimal.ZERO) > 0) {
                    sumPast = sumPast.add(spentPastMonth);
                }
                countPast++;
            }

            BigDecimal avg = countPast > 0 ? sumPast.divide(BigDecimal.valueOf(countPast), 2, RoundingMode.HALF_UP) : BigDecimal.ZERO;

            categoryReports.add(new ReportResponseDTO.CategoryReportDTO(
                cat.getName(),
                spent,
                planned,
                avg,
                expenseOnly
            ));
        }

        List<ReportResponseDTO.MonthlyTrendDTO> monthlyTrends = new ArrayList<>();

        for (int i = 5; i >= 0; i--) {
            LocalDate targetDate = baseDate.minusMonths(i);
            int y = targetDate.getYear();
            int m = targetDate.getMonthValue();

            List<Transaction> mTx = txByMonth.getOrDefault(YearMonth.of(y, m), Collections.emptyList());
            BigDecimal inc = BigDecimal.ZERO;
            BigDecimal exp = BigDecimal.ZERO;

            for (Transaction t : mTx) {
                BigDecimal amt = t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO;
                boolean isInvestment = t.getCategory() != null && t.getCategory().isInvestment();
                if (t.getTransactionType() == TransactionType.INCOME) {
                    inc = inc.add(amt);
                } else if (t.getTransactionType() == TransactionType.EXPENSE && !isInvestment) {
                    exp = exp.add(amt);
                }
            }

            String monthName = "%02d/%d".formatted(m, y);
            monthlyTrends.add(new ReportResponseDTO.MonthlyTrendDTO(monthName, inc, exp));
        }

        return new ReportResponseDTO(totalIncome, totalExpense, categoryReports, monthlyTrends);
    }
}
