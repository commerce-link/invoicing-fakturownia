package pl.commercelink.invoicing.fakturownia;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.commercelink.invoicing.api.InvoiceDirection;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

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
}
