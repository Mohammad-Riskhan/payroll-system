package com.payroll.service;

import com.payroll.dto.BankTransferBatchResponse;
import com.payroll.dto.PayrollRunLineResponse;
import com.payroll.dto.PayrollRunResponse;
import com.payroll.entity.PayrollRunLine;

import java.util.List;

public interface PayrollEngineService {
    PayrollRunResponse calculatePayroll(String periodCode);
    PayrollRunResponse lockPayroll(Long payrollRunId);
    PayrollRunResponse getPayrollRun(Long payrollRunId);
    PayrollRunResponse getPayrollRunByPeriod(String periodCode);
    List<PayrollRunResponse> getAllPayrollRuns();
    List<PayrollRunLineResponse> getPayrollRunLines(Long payrollRunId);
    /** Lines to pay by bank transfer; fails unless the run is locked and every account is known. */
    List<PayrollRunLine> getPayableLines(Long payrollRunId);
    BankTransferBatchResponse generateBankTransferBatch(Long payrollRunId);
    List<BankTransferBatchResponse> getBankTransferBatches(Long payrollRunId);
}
