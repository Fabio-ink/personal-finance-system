package br.com.fabioprada.financial.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "categories", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "name", "user_id" })
}, indexes = {
        @Index(name = "idx_category_user", columnList = "user_id")
})
@Getter
@Setter
@JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class Category {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnore
    private User user;

    @JsonIgnore
    public boolean isInvestment() {
        return isInvestmentName(getName());
    }

    public static boolean isInvestmentName(String categoryName) {
        if (categoryName == null) {
            return false;
        }
        String normalizedName = categoryName.trim().toLowerCase();
        return "investimentos".equals(normalizedName)
                || "investments".equals(normalizedName)
                || "investimento".equals(normalizedName);
    }
}