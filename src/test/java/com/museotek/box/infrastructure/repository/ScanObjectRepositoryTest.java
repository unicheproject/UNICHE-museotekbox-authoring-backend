package com.museotek.box.infrastructure.repository;

import com.museotek.box.domain.carddesign.CardKind;
import com.museotek.box.domain.scanobject.ScanObject;
import com.museotek.box.support.TestcontainersConfiguration;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void countPiecesByOrg_countsEveryKindButDrafts_perOrganisation() {
        UUID museum = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID notAsked = UUID.randomUUID();
        card(museum, null);
        card(museum, null);
        ScanObject draft = new ScanObject();
        draft.setKind(CardKind.DRAFT);
        draft.setOrgId(museum);
        em.persistAndFlush(draft);
        card(other, null);
        card(notAsked, null);

        assertThat(scanObjectRepository.countPiecesByOrg(Set.of(museum, other, UUID.randomUUID())))
                .extracting(OrgCount::getOrgId, OrgCount::getTotal)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(museum, 2L),
                        org.assertj.core.groups.Tuple.tuple(other, 1L));
    }

    @Test
    void aSecondCardWithTheSameTag_isRefusedByNameOfItsConstraint() {
        String tag = "T-" + UUID.randomUUID();
        card(UUID.randomUUID(), tag);
        ScanObject second = new ScanObject();
        second.setKind(CardKind.COLOURED_CARD);
        second.setType("RED");
        second.setOrgId(UUID.randomUUID());
        second.setRfidTag(tag);

        // GlobalExceptionHandler maps the refusal to DUPLICATE_RFID_TAG by this constraint name.
        assertThatThrownBy(() -> scanObjectRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasCauseInstanceOf(ConstraintViolationException.class)
                .cause().extracting("constraintName").isEqualTo("uk_scan_objects_rfid_tag");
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
