export const isInvestmentCategory = (categoryName) => {
  if (!categoryName) return false;
  const normalized = categoryName.trim().toLowerCase();
  return normalized === 'investimentos' || normalized === 'investments' || normalized === 'investimento';
};

export const isInvestmentTransaction = (transaction) => {
  return isInvestmentCategory(transaction?.category?.name || transaction?.categoryName);
};
