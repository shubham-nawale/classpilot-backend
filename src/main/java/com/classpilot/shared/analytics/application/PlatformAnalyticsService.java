package com.classpilot.shared.analytics.application;

import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.shared.analytics.application.dto.PlatformAnalytics;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlatformAnalyticsService {

    private final OrganizationRepository organizationRepository;
    private final InstitutionRepository institutionRepository;
    private final SchoolClassRepository schoolClassRepository;
    private final SchoolSectionRepository schoolSectionRepository;
    private final InstitutionMembershipRepository institutionMembershipRepository;

    public PlatformAnalyticsService(
            OrganizationRepository organizationRepository,
            InstitutionRepository institutionRepository,
            SchoolClassRepository schoolClassRepository,
            SchoolSectionRepository schoolSectionRepository,
            InstitutionMembershipRepository institutionMembershipRepository) {
        this.organizationRepository = organizationRepository;
        this.institutionRepository = institutionRepository;
        this.schoolClassRepository = schoolClassRepository;
        this.schoolSectionRepository = schoolSectionRepository;
        this.institutionMembershipRepository = institutionMembershipRepository;
    }

    @Transactional(readOnly = true)
    public PlatformAnalytics getPlatformAnalytics() {
        return new PlatformAnalytics(
                organizationRepository.countByStatus(OrganizationStatus.ACTIVE),
                institutionRepository.countByStatus(InstitutionStatus.ACTIVE),
                schoolClassRepository.countByStatus("ACTIVE"),
                schoolSectionRepository.countByStatus("ACTIVE"),
                institutionMembershipRepository.countDistinctActiveStudentsAcrossActiveInstitutions(
                        InstitutionStatus.ACTIVE, OrganizationStatus.ACTIVE));
    }
}
