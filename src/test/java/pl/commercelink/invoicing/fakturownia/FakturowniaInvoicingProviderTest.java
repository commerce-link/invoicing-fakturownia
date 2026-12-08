package pl.commercelink.invoicing.fakturownia;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.commercelink.invoicing.api.Invoice;
import pl.commercelink.invoicing.api.InvoiceDirection;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FakturowniaInvoicingProviderTest {

    private static final String ORDER_NUMBER = "ZA/IE-26/02058432";
    private static final String COST_INVOICES_OF_ORDER = "/invoices.json?api_token=key&income=no&query=" + ORDER_NUMBER;
    private static final String SALE_INVOICES_OF_ORDER = "/invoices.json?api_token=key&query=" + ORDER_NUMBER;
    private static final String INVOICE_BY_ID = "/invoices/611519899.json?api_token=key";

    private static final ObjectMapper JSON = new ObjectMapper();

    @Mock
    private FakturowniaHttpClient httpClient;

    private FakturowniaInvoicingProvider provider;

    @BeforeEach
    void setUp() {
        provider = new FakturowniaInvoicingProvider(httpClient, "key", "1");
    }

    @Test
    void findsCostInvoiceReceivedFromKsefByItsTransactionOrder() {
        // given
        when(httpClient.fetchList(COST_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("null")));
        when(httpClient.fetch(INVOICE_BY_ID, GetInvoiceResult.class))
                .thenReturn(invoice(receivedFromKsef("ZA/IE-26/02058432")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Purchase);

        // then
        assertEquals(1, found.size());
        assertEquals("611519899", found.getFirst().id());
        assertEquals("FA/ZA-26/00267139", found.getFirst().number());
        assertEquals(ORDER_NUMBER, found.getFirst().orderId());
        assertEquals(1, found.getFirst().positions().size());
    }

    @Test
    void leavesOutCostInvoiceReceivedFromKsefForAnotherOrder() {
        // given
        when(httpClient.fetchList(COST_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("null")));
        when(httpClient.fetch(INVOICE_BY_ID, GetInvoiceResult.class))
                .thenReturn(invoice(receivedFromKsef("ZA/IE-26/02058432-A")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Purchase);

        // then
        assertTrue(found.isEmpty());
    }

    @Test
    void leavesOutCostInvoiceWithoutAnyOrderNumber() {
        // given
        when(httpClient.fetchList(COST_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("\"\"")));
        when(httpClient.fetch(INVOICE_BY_ID, GetInvoiceResult.class))
                .thenReturn(invoice(listedInvoice("\"\"")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Purchase);

        // then
        assertTrue(found.isEmpty());
    }

    @Test
    void findsCostInvoiceWithOrderNumberWithoutReadingItAgain() {
        // given
        when(httpClient.fetchList(COST_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("\"ZA/IE-26/02058432\"")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Purchase);

        // then
        assertEquals(1, found.size());
        assertEquals(ORDER_NUMBER, found.getFirst().orderId());
        verify(httpClient, never()).fetch(anyString(), any());
    }

    @Test
    void doesNotReadCostInvoiceOfAnotherOrderAgain() {
        // given
        when(httpClient.fetchList(COST_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("\"ZA/IE-26/02058432-A\"")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Purchase);

        // then
        assertTrue(found.isEmpty());
        verify(httpClient, never()).fetch(anyString(), any());
    }

    @Test
    void doesNotReadSaleInvoiceWithoutOrderNumberAgain() {
        // given
        when(httpClient.fetchList(SALE_INVOICES_OF_ORDER, GetInvoiceResult.class))
                .thenReturn(invoices(listedInvoice("null")));

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId(ORDER_NUMBER, InvoiceDirection.Sale);

        // then
        assertTrue(found.isEmpty());
        verify(httpClient, never()).fetch(anyString(), any());
    }

    /** The list of invoices carries neither the positions nor transaction_orders. */
    private static String listedInvoice(String oid) {
        return """
                {
                  "id": 611519899,
                  "number": "FA/ZA-26/00267139",
                  "oid": %s,
                  "kind": "vat",
                  "status": "issued",
                  "approval_status": "received",
                  "price_net": "13577.9",
                  "price_gross": "16700.82",
                  "currency": "PLN",
                  "exchange_rate": "1.0",
                  "paid": "0.0",
                  "payment_to": "2026-12-21",
                  "seller_name": "MADMAN GAMING sp. z o.o.",
                  "buyer_name": "ACTION S.A.",
                  "gov_id": "5271107221-20261207-749CA7800001-0D",
                  "view_url": "https://example.fakturownia.pl/f/1"
                }
                """.formatted(oid);
    }

    private static String receivedFromKsef(String orderNumber) {
        return """
                {
                  "id": 611519899,
                  "number": "FA/ZA-26/00267139",
                  "oid": null,
                  "kind": "vat",
                  "status": "issued",
                  "approval_status": "received",
                  "price_net": "13577.9",
                  "price_gross": "16700.82",
                  "currency": "PLN",
                  "exchange_rate": "1.0",
                  "paid": "0.0",
                  "payment_to": "2026-12-21",
                  "seller_name": "MADMAN GAMING sp. z o.o.",
                  "buyer_name": "ACTION S.A.",
                  "gov_id": "5271107221-20261207-749CA7800001-0D",
                  "view_url": "https://example.fakturownia.pl/f/1",
                  "positions": [
                    {"id": 1, "name": "Karta graficzna", "quantity": "1.0", "total_price_net": "13577.9",
                     "total_price_gross": "16700.82", "tax": "23"}
                  ],
                  "transaction_orders": [
                    {"id": 10650524, "order_date": "2026-12-07", "order_number": "%s", "row_number": 1}
                  ]
                }
                """.formatted(orderNumber);
    }

    private static GetInvoiceResult invoice(String json) {
        try {
            return JSON.readValue(json, GetInvoiceResult.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private static List<GetInvoiceResult> invoices(String... jsons) {
        try {
            return JSON.readValue("[" + String.join(",", jsons) + "]", new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(e);
        }
    }

}
