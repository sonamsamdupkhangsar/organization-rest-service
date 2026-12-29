package me.sonam.organization;

import java.util.UUID;
import me.sonam.organization.handler.service.MemberClientRoleCleanup;
import me.sonam.organization.handler.service.OrganizationAssociation;
import me.sonam.organization.repo.OrganizationUserRepository;
import me.sonam.organization.repo.UserDefaultOrganizationRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.mockito.Mockito.*;

class MemberRemovalCleanupTest {
    @Test
    void lastOrganizationMemberCannotBeRemoved() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        MemberClientRoleCleanup memberClientRoleCleanup = mock(MemberClientRoleCleanup.class);
        OrganizationUserRepository organizationUserRepository = mock(OrganizationUserRepository.class);
        UserDefaultOrganizationRepository userDefaultOrganizationRepository = mock(UserDefaultOrganizationRepository.class);
        OrganizationAssociation organizationAssociation = new OrganizationAssociation();
        ReflectionTestUtils.setField(organizationAssociation, "memberClientRoleCleanup", memberClientRoleCleanup);
        ReflectionTestUtils.setField(organizationAssociation, "organizationUserRepository", organizationUserRepository);
        ReflectionTestUtils.setField(organizationAssociation, "userDefaultOrganizationRepository", userDefaultOrganizationRepository);
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)).thenReturn(Mono.just(false));
        when(organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId))
                .thenReturn(Mono.just(0L));

        StepVerifier.create(organizationAssociation.removeUserFromOrganization(userId, organizationId))
                .expectErrorSatisfies(error -> {
                    Assertions.assertInstanceOf(ResponseStatusException.class, error);
                    Assertions.assertEquals(HttpStatus.CONFLICT, ((ResponseStatusException) error).getStatusCode());
                    Assertions.assertTrue(error.getMessage().contains("Cannot remove the last user"));
                })
                .verify();

        verify(memberClientRoleCleanup, never()).removeMemberClientRoles(organizationId, userId);
        verifyNoInteractions(userDefaultOrganizationRepository);
        verify(organizationUserRepository, never()).deleteByOrganizationIdAndUserId(organizationId, userId);
    }

    @Test
    void lastOrganizationMemberCannotRemoveTheirOwnMembership() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        MemberClientRoleCleanup memberClientRoleCleanup = mock(MemberClientRoleCleanup.class);
        OrganizationUserRepository organizationUserRepository = mock(OrganizationUserRepository.class);
        UserDefaultOrganizationRepository userDefaultOrganizationRepository = mock(UserDefaultOrganizationRepository.class);
        OrganizationAssociation organizationAssociation = new OrganizationAssociation();
        ReflectionTestUtils.setField(organizationAssociation, "memberClientRoleCleanup", memberClientRoleCleanup);
        ReflectionTestUtils.setField(organizationAssociation, "organizationUserRepository", organizationUserRepository);
        ReflectionTestUtils.setField(organizationAssociation, "userDefaultOrganizationRepository", userDefaultOrganizationRepository);
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)).thenReturn(Mono.just(false));
        when(organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId))
                .thenReturn(Mono.just(0L));

        StepVerifier.create(organizationAssociation.deleteOrganizationForUser(organizationId, userId))
                .expectErrorSatisfies(error -> {
                    Assertions.assertInstanceOf(ResponseStatusException.class, error);
                    Assertions.assertEquals(HttpStatus.CONFLICT, ((ResponseStatusException) error).getStatusCode());
                    Assertions.assertTrue(error.getMessage().contains("Cannot remove yourself as the last user"));
                })
                .verify();

        verifyNoInteractions(userDefaultOrganizationRepository);
        verify(organizationUserRepository, never()).deleteByOrganizationIdAndUserId(organizationId, userId);
    }

    @Test
    void cleanupFailurePreservesMembershipAndDefaultSelection() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        MemberClientRoleCleanup memberClientRoleCleanup = mock(MemberClientRoleCleanup.class);
        OrganizationUserRepository organizationUserRepository = mock(OrganizationUserRepository.class);
        UserDefaultOrganizationRepository userDefaultOrganizationRepository = mock(UserDefaultOrganizationRepository.class);
        OrganizationAssociation organizationAssociation = new OrganizationAssociation();
        ReflectionTestUtils.setField(organizationAssociation, "memberClientRoleCleanup", memberClientRoleCleanup);
        ReflectionTestUtils.setField(organizationAssociation, "organizationUserRepository", organizationUserRepository);
        ReflectionTestUtils.setField(organizationAssociation, "userDefaultOrganizationRepository", userDefaultOrganizationRepository);
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)).thenReturn(Mono.just(false));
        when(organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId))
                .thenReturn(Mono.just(1L));
        when(memberClientRoleCleanup.removeMemberClientRoles(organizationId, userId))
                .thenReturn(Mono.error(new IllegalStateException("Role service unavailable")));

        StepVerifier.create(organizationAssociation.removeUserFromOrganization(userId, organizationId))
                .expectErrorMessage("Role service unavailable")
                .verify();

        verify(organizationUserRepository, never()).deleteByOrganizationIdAndUserId(organizationId, userId);
        verifyNoInteractions(userDefaultOrganizationRepository);
    }

    @Test
    void membershipIsRemovedOnlyAfterCleanupCompletes() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        MemberClientRoleCleanup memberClientRoleCleanup = mock(MemberClientRoleCleanup.class);
        OrganizationUserRepository organizationUserRepository = mock(OrganizationUserRepository.class);
        UserDefaultOrganizationRepository userDefaultOrganizationRepository = mock(UserDefaultOrganizationRepository.class);
        OrganizationAssociation organizationAssociation = new OrganizationAssociation();
        ReflectionTestUtils.setField(organizationAssociation, "memberClientRoleCleanup", memberClientRoleCleanup);
        ReflectionTestUtils.setField(organizationAssociation, "organizationUserRepository", organizationUserRepository);
        ReflectionTestUtils.setField(organizationAssociation, "userDefaultOrganizationRepository", userDefaultOrganizationRepository);
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)).thenReturn(Mono.just(false));
        when(organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId))
                .thenReturn(Mono.just(1L));
        when(memberClientRoleCleanup.removeMemberClientRoles(organizationId, userId)).thenReturn(Mono.empty());
        when(userDefaultOrganizationRepository.deleteByUserIdAndOrganizationId(userId, organizationId)).thenReturn(Mono.just(1));
        when(organizationUserRepository.deleteByOrganizationIdAndUserId(organizationId, userId)).thenReturn(Mono.just(1));

        StepVerifier.create(organizationAssociation.removeUserFromOrganization(userId, organizationId))
                .expectNext("deleted by organizationId and userId")
                .verifyComplete();

        var order = inOrder(memberClientRoleCleanup, userDefaultOrganizationRepository, organizationUserRepository);
        order.verify(memberClientRoleCleanup).removeMemberClientRoles(organizationId, userId);
        order.verify(userDefaultOrganizationRepository).deleteByUserIdAndOrganizationId(userId, organizationId);
        order.verify(organizationUserRepository).deleteByOrganizationIdAndUserId(organizationId, userId);
    }

    @Test
    void organizationAdminCannotBeRemovedFromOrganization() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        MemberClientRoleCleanup memberClientRoleCleanup = mock(MemberClientRoleCleanup.class);
        OrganizationUserRepository organizationUserRepository = mock(OrganizationUserRepository.class);
        OrganizationAssociation organizationAssociation = new OrganizationAssociation();
        ReflectionTestUtils.setField(organizationAssociation, "memberClientRoleCleanup", memberClientRoleCleanup);
        ReflectionTestUtils.setField(organizationAssociation, "organizationUserRepository", organizationUserRepository);
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)).thenReturn(Mono.just(true));

        StepVerifier.create(organizationAssociation.removeUserFromOrganization(userId, organizationId))
                .expectErrorSatisfies(error -> {
                    Assertions.assertInstanceOf(ResponseStatusException.class, error);
                    Assertions.assertEquals(HttpStatus.CONFLICT, ((ResponseStatusException) error).getStatusCode());
                    Assertions.assertEquals("An OrgAdmin cannot be removed from an organization",
                            ((ResponseStatusException) error).getReason());
                })
                .verify();

        verify(organizationUserRepository, never()).countByOrganizationIdAndUserIdNot(organizationId, userId);
        verifyNoInteractions(organizationUserRepository);
    }
}
