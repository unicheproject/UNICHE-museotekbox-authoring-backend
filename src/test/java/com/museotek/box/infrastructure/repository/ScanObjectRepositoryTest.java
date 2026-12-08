package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Scan object queries against real Postgres + Liquibase.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class ScanObjectRepositoryTest {

    @Autowired
    private TestEntityManager em;
    @Autowired
    private ScanObjectRepository scanObjectRepository;

    @Test
    void findTakenRfidTags_findsTagsOnAnyOrganisationsCards() {
        String suffix = UUID.randomUUID().toString();
        card(UUID.randomUUID(), "A-" + suffix);
        card(UUID.randomUUID(), "B-" + suffix);
        card(UUID.randomUUID(), null);

        assertThat(scanObjectRepository.findTakenRfidTags(Set.of("A-" + suffix, "B-" + suffix, "C-" + suffix)))
                .containsExactlyInAnyOrder("A-" + suffix, "B-" + suffix);
        assertThat(scanObjectRepository.findTakenRfidTags(Set.of("C-" + suffix))).isEmpty();
    }

    private void card(UUID org, String rfidTag) {
        ScanObject card = new ScanObject();
        card.setKind(CardKind.COLOURED_CARD);
        card.setType("RED");
        card.setOrgId(org);
        card.setRfidTag(rfidTag);
        em.persistAndFlush(card);
    }
}
