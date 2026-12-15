package com.museotek.box.application.organisation;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/** Everyone associated with one org: see {@link OrgMembersCollector} for where each field comes from. */
@Service
public class ListOrgMembersQuery {

    private final OrgMembersCollector collector;

    public ListOrgMembersQuery(OrgMembersCollector collector) {
        this.collector = collector;
    }

    public List<OrgMemberView> execute(UUID orgId) {
        return collector.forOrgs(List.of(orgId)).get(orgId);
    }
}
