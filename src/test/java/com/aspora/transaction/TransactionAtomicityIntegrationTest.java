package com.aspora.transaction;

import com.aspora.TmsApi;
import com.aspora.account.repository.LedgerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

// proves debit + credit + ledger lines are all-or-nothing: we break the DB write halfway through
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TransactionAtomicityIntegrationTest {

    @Autowired
    TestRestTemplate http;

    @MockitoSpyBean
    LedgerRepository ledgerRepository;

    @Test
    void failureAfterTheDebitRollsEverythingBack() {
        TmsApi api = new TmsApi(http);
        String alice = api.newUser("Alice");
        String bob = api.newUser("Bob");
        String a = api.fundedAccount(alice, "500");
        String b = api.openAccount(bob);

        // balances are already updated and the DEBIT line is written; the CREDIT line then blows up
        doCallRealMethod().doThrow(new RuntimeException("ledger write failed")).when(ledgerRepository).save(any());
        ResponseEntity<Map> res = api.transfer(alice, a, b, "100");
        reset(ledgerRepository);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(api.balance(alice, a)).isEqualByComparingTo("500");
        assertThat(api.balance(bob, b)).isEqualByComparingTo("0");
        assertThat(api.ledger(alice, a).getBody()).hasSize(1); // only the funding deposit, no orphan DEBIT
        assertThat(api.ledger(bob, b).getBody()).isEmpty();

        List<Map> history = api.transactionsOf(alice, a).getBody();
        Map last = history.get(history.size() - 1);
        assertThat(last.get("status")).isEqualTo("FAILED");
        assertThat(last.get("failureReason")).isEqualTo("System error: ledger write failed");
        System.out.println("after injected failure: " + last);
    }
}
