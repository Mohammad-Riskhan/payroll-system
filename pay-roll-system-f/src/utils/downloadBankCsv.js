import { reportApi } from '../api/reportApi';

// Errors of a blob request arrive as a blob too, so unpack the server's message.
const readErrorMessage = async (err) => {
  try {
    return JSON.parse(await err.response.data.text()).message;
  } catch {
    return null;
  }
};

export const downloadBankCsv = async (payrollRunId) => {
  let blob;
  try {
    blob = await reportApi.downloadBankTransferCsv(payrollRunId);
  } catch (err) {
    throw new Error((await readErrorMessage(err)) || 'Failed to download the bank CSV.', { cause: err });
  }

  const url = window.URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `bank-transfer-run-${payrollRunId}.csv`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.URL.revokeObjectURL(url);
};
