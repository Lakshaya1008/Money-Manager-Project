package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.dto.TransactionDTO;
import in.lakshayajain.moneymanager.entity.TransactionType;
import in.lakshayajain.moneymanager.service.ExcelService;
import in.lakshayajain.moneymanager.service.TransactionService;
import in.lakshayajain.moneymanager.util.DateRange;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ExcelControllerTest {

    private final ExcelService excelService = mock(ExcelService.class);
    private final TransactionService transactionService = mock(TransactionService.class);
    private final HttpServletResponse response = mock(HttpServletResponse.class);
    private final ExcelController controller = new ExcelController(excelService, transactionService);

    @Test
    void downloadFullReport_fetchesEveryKindBeforeOpeningResponseStream() throws Exception {
        ServletOutputStream outputStream = new TestServletOutputStream();
        List<TransactionDTO> entries = List.of(TransactionDTO.builder().type(TransactionType.INCOME).name("Salary")
                .amount(new BigDecimal("1000.00")).date(LocalDateTime.now()).build());
        var every = EnumSet.allOf(TransactionType.class);
        var range = DateRange.of(null, null);
        when(transactionService.search(every, 0, range, "")).thenReturn(entries);
        when(response.getOutputStream()).thenReturn(outputStream);

        controller.downloadFullReport(response, null, null, "", 0);

        InOrder inOrder = inOrder(transactionService, response, excelService);
        inOrder.verify(transactionService).search(every, 0, range, "");
        inOrder.verify(response).setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        inOrder.verify(response).setHeader(eq("Content-Disposition"), eq("attachment; filename=full_report_all_to_latest.xlsx"));
        inOrder.verify(response).getOutputStream();
        inOrder.verify(excelService).writeFullReportToExcel(outputStream, entries);
    }

    @Test
    void downloadFullReport_doesNotOpenResponseStreamWhenTheReadFails() throws Exception {
        when(transactionService.search(EnumSet.allOf(TransactionType.class), 0, DateRange.of(null, null), ""))
                .thenThrow(new RuntimeException("DB failure"));

        assertThrows(RuntimeException.class, () -> controller.downloadFullReport(response, null, null, "", 0));

        verify(response, never()).getOutputStream();
        verifyNoInteractions(excelService);
    }

    private static final class TestServletOutputStream extends ServletOutputStream {
        private final ByteArrayOutputStream delegate = new ByteArrayOutputStream();

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setWriteListener(WriteListener writeListener) {
        }

        @Override
        public void write(int b) throws IOException {
            delegate.write(b);
        }
    }
}
