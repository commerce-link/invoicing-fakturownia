package pl.commercelink.invoicing.fakturownia;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.commercelink.invoicing.api.Invoice;
import pl.commercelink.invoicing.api.InvoiceDirection;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakturowniaInvoicingProviderTest {

    private FakturowniaApiStub api;
    private FakturowniaInvoicingProvider provider;

    @BeforeEach
    void startApi() throws IOException {
        api = new FakturowniaApiStub();
        provider = new FakturowniaInvoicingProvider(api.url(), "secret-token", "1");
    }

    @AfterEach
    void stopApi() {
        api.close();
    }

    @Test
    void tokenGoesInTheHeaderAndNeverInTheAddress() {
        // given
        api.answers(200, "[]");

        // when
        provider.fetchInvoicesByOrderId("ZK/1", InvoiceDirection.Purchase);
        provider.fetchBillingPartyByShortcut("Acme");
        provider.approveInvoiceById("9", InvoiceDirection.Purchase);
        provider.fetchInvoicePdf("9");

        // then
        assertThat(api.requests()).hasSize(4).allSatisfy(request -> {
            assertThat(request.rawUri()).doesNotContain("secret-token").doesNotContain("api_token");
            assertThat(request.authorization()).isEqualTo("Bearer secret-token");
        });
    }

    @Test
    void orderNumberWithASpaceIsSentEncodedAndFindsItsInvoice() {
        // given
        api.answers(200, "[{\"id\":9,\"number\":\"PF 6\",\"oid\":\"ZK 123/2026\"}]");

        // when
        List<Invoice> found = provider.fetchInvoicesByOrderId("ZK 123/2026", InvoiceDirection.Purchase);

        // then
        assertThat(found).extracting(Invoice::id).containsExactly("9");
        assertThat(api.requests().getFirst().rawUri()).isEqualTo("/invoices.json?income=no&query=ZK+123%2F2026");
    }

    @Test
    void missingOrderNumberFindsNothingWithoutAsking() {
        // when / then
        assertThat(provider.fetchInvoicesByOrderId(null, InvoiceDirection.Purchase)).isEmpty();
        assertThat(provider.fetchInvoicesByOrderId(" ", InvoiceDirection.Purchase)).isEmpty();
        assertThat(api.requests()).isEmpty();
    }

    @Test
    void unknownInvoiceIdAnswersNull() {
        // given
        api.answers(404, "{\"status\":404,\"error\":\"Not Found\"}");

        // when / then
        assertThat(provider.fetchInvoiceById("999", InvoiceDirection.Purchase)).isNull();
    }

    @Test
    void invoiceIdThatIsNotANumberAnswersNullWithoutAsking() {
        // when / then
        assertThat(provider.fetchInvoiceById("ZK 123/2026", InvoiceDirection.Purchase)).isNull();
        assertThat(api.requests()).isEmpty();
    }

    @Test
    void refusedTokenIsAnErrorNotAMissingInvoice() {
        // given
        api.answers(401, "{\"code\":\"error\"}");

        // when / then
        assertThatThrownBy(() -> provider.fetchInvoiceById("9", InvoiceDirection.Purchase))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("401");
    }

    @Test
    void shortcutWithSpecialCharactersIsSentEncoded() {
        // given
        api.answers(200, "[]");

        // when
        provider.fetchBillingPartyByShortcut("A&B Sp. z o.o.");

        // then
        assertThat(api.requests().getFirst().rawUri()).isEqualTo("/clients.json?shortcut=A%26B+Sp.+z+o.o.");
    }
}
