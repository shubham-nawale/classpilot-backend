package com.classpilot.shared.analytics.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.InstitutionStatus;
import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.organization.domain.repository.InstitutionRepository;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import com.classpilot.organization.domain.repository.SchoolClassRepository;
import com.classpilot.organization.domain.repository.SchoolSectionRepository;
import com.classpilot.shared.analytics.application.dto.PlatformAnalytics;
import com.classpilot.shared.identity.infrastructure.persistence.repository.InstitutionMembershipRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformAnalyticsServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private InstitutionRepository institutionRepository;

    @Mock
    private SchoolClassRepository schoolClassRepository;

    @Mock
    private SchoolSectionRepository schoolSectionRepository;

    @Mock
    private InstitutionMembershipRepository institutionMembershipRepository;

    @InjectMocks
    private PlatformAnalyticsService service;

    @Test
    void returnsLivePlatformCountsFromRepositories() {
        when(organizationRepository.countByStatus(OrganizationStatus.ACTIVE)).thenReturn(3L);
        when(institutionRepository.countByStatus(InstitutionStatus.ACTIVE)).thenReturn(4L);
        when(schoolClassRepository.countByStatus("ACTIVE")).thenReturn(18L);
        when(schoolSectionRepository.countByStatus("ACTIVE")).thenReturn(54L);
        when(institutionMembershipRepository.countDistinctActiveStudentsAcrossActiveInstitutions(
                InstitutionStatus.ACTIVE, OrganizationStatus.ACTIVE))
                .thenReturn(120L);

        assertEquals(new PlatformAnalytics(3, 4, 18, 54, 120), service.getPlatformAnalytics());
    }
}
