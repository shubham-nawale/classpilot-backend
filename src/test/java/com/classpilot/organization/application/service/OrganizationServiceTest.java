package com.classpilot.organization.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.classpilot.organization.domain.enums.OrganizationStatus;
import com.classpilot.organization.domain.model.Organization;
import com.classpilot.organization.domain.repository.OrganizationRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;

    @InjectMocks
    private OrganizationService organizationService;

    @Test
    void listsOnlyActiveOrganizationsInNameOrder() {
        List<Organization> organizations = List.of(
                new Organization("North Academy", "NORTH"),
                new Organization("South Academy", "SOUTH"));
        when(organizationRepository.findByStatusOrderByNameAsc(OrganizationStatus.ACTIVE))
                .thenReturn(organizations);

        assertEquals(organizations, organizationService.listActiveOrganizations());
        verify(organizationRepository).findByStatusOrderByNameAsc(OrganizationStatus.ACTIVE);
    }
}
