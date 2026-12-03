UPDATE gcmb.finance_expense_request
SET status = 'WAITING_HEAD_OFFICE',
    approval_threshold_amount = 3000000
WHERE origin = 'BRANCH_MANAGER'
  AND kind = 'REIMBURSEMENT'
  AND amount > 3000000
  AND head_office_reviewed_by IS NULL
  AND status IN ('WAITING_ACCOUNTANT', 'APPROVED_TO_PAY');
