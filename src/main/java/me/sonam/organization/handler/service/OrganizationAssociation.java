package me.sonam.organization.handler.service;

import me.sonam.organization.config.OrganizationUserLimitProperties;
import me.sonam.organization.handler.OrgException;
import me.sonam.organization.handler.OrganizationMemberLimitException;
import me.sonam.organization.handler.OrganizationBehavior;
import me.sonam.organization.handler.OrganizationBody;
import me.sonam.organization.handler.OrganizationUserBody;
import me.sonam.organization.handler.SubdomainOrganizationUser;
import me.sonam.organization.repo.OrganizationPositionRepository;
import me.sonam.organization.repo.OrganizationRepository;
import me.sonam.organization.repo.OrganizationUserRepository;
import me.sonam.organization.repo.SubdomainOrganizationRepository;
import me.sonam.organization.repo.SubdomainRepository;
import me.sonam.organization.repo.UserDefaultOrganizationRepository;
import me.sonam.organization.repo.entity.Organization;
import me.sonam.organization.repo.entity.OrganizationUser;
import me.sonam.organization.repo.entity.Subdomain;
import me.sonam.organization.repo.entity.SubdomainOrganization;
import me.sonam.organization.repo.entity.UserDefaultOrganization;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class OrganizationAssociation implements OrganizationBehavior {
    private static final Logger LOG = LoggerFactory.getLogger(OrganizationAssociation.class);

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationUserRepository organizationUserRepository;

    @Autowired
    private OrganizationPositionRepository organizationPositionRepository;

    @Autowired
    private SubdomainRepository subdomainRepository;

    @Autowired
    private SubdomainOrganizationRepository subdomainOrganizationRepository;

    @Autowired
    private UserDefaultOrganizationRepository userDefaultOrganizationRepository;

    @Autowired
    private OrganizationUserLimitProperties organizationUserLimitProperties;

    @Autowired
    private MemberClientRoleCleanup memberClientRoleCleanup;

    @Override
    public Mono<Page<Organization>> getOrganizationsByOwnerId(UUID ownerId, Pageable pageable) {
        LOG.info("get all organizations");

        return organizationRepository.findByCreatorUserId(ownerId, pageable).collectList()
                .doOnNext(organizations -> {
                    LOG.info("organizations found by ownerId: {}, {}", ownerId, organizations);
                })

                .zipWith(organizationRepository.countByCreatorUserId(ownerId))
                .map(objects -> new PageImpl<>(objects.getT1(), pageable, objects.getT2()));
    }

    @Override
    public Mono<Organization> getOrganizationById(UUID organizationId) {
        LOG.info("find organization by id");
        return organizationRepository.findById(organizationId).
        switchIfEmpty(Mono.error(new OrgException("No organization found with id")));
    }

    @Override
    public Mono<Subdomain> getSubdomainByHost(String subdomain) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("find subdomain by host {}", normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .switchIfEmpty(Mono.error(new OrgException("No subdomain found")));
    }

    @Override
    public Mono<Organization> getOrganizationBySubdomain(String subdomain) {
        LOG.info("find organization by subdomain {}", subdomain);
        return findOrganizationsByMappedSubdomain(normalizeSubdomain(subdomain))
                .next()
                .switchIfEmpty(Mono.error(new OrgException("No organization found with subdomain")));
    }

    @Override
    public Mono<Page<Organization>> getOrganizationsBySubdomain(String subdomain, Pageable pageable) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("find organizations by subdomain {}", normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .switchIfEmpty(Mono.error(new OrgException("No subdomain found")))
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .findBySubdomainIdOrderByCreatedAsc(subdomainEntity.getId(), pageable)
                        .map(SubdomainOrganization::getOrganizationId)
                        .concatMap(organizationRepository::findById)
                        .collectList()
                        .zipWith(subdomainOrganizationRepository.countBySubdomainId(subdomainEntity.getId()))
                        .map(objects -> new PageImpl<>(objects.getT1(), pageable, objects.getT2())));
    }

    @Override
    public Mono<Page<SubdomainOrganizationUser>> getUsersBySubdomain(String subdomain, Pageable pageable) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("find users by subdomain {}", normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .switchIfEmpty(Mono.error(new OrgException("No subdomain found")))
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .findBySubdomainIdOrderByCreatedAsc(subdomainEntity.getId())
                        .concatMap(subdomainOrganization -> organizationRepository
                                .findById(subdomainOrganization.getOrganizationId())
                                .flatMapMany(organization -> organizationUserRepository
                                        .findByOrganizationId(organization.getId())
                                        .map(organizationUser -> new SubdomainOrganizationUser(
                                                organizationUser.getUserId(), organization.getId(), organization.getName()))))
                        .collectList()
                        .map(memberships -> {
                            List<SubdomainOrganizationUser> pageContent = memberships.stream()
                                        .skip(pageable.getOffset())
                                        .limit(pageable.getPageSize())
                                        .toList();
                            return new PageImpl<SubdomainOrganizationUser>(pageContent, pageable, memberships.size());
                        }));
    }

    @Override
    public Mono<Boolean> userExistsInSubdomainOrganization(String subdomain, UUID userId, UUID organizationId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("check user {} exists in organization {} mapped to subdomain {}",
                userId, organizationId, normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .existsBySubdomainIdAndOrganizationId(subdomainEntity.getId(), organizationId))
                .defaultIfEmpty(false)
                .flatMap(mapped -> {
                    if (!mapped) {
                        return Mono.just(false);
                    }
                    return organizationUserRepository.existsByOrganizationIdAndUserId(organizationId, userId);
                });
    }

    @Override
    public Mono<Boolean> organizationExistsInSubdomain(String subdomain, UUID organizationId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("check if organization {} is mapped to subdomain {}", organizationId, normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .existsBySubdomainIdAndOrganizationId(subdomainEntity.getId(), organizationId))
                .defaultIfEmpty(false);
    }

    @Override
    public Mono<List<Organization>> getOrganizationByIds(List<UUID> organizationIdList) {
        LOG.info("find organization by id list {}", organizationIdList);

        return organizationRepository.findByIdIn(organizationIdList).collectList();
    }

    @Override
    public Mono<Organization> createOrganization(Mono<OrganizationBody> organizationBodyMono) {
        LOG.info("create organization");

        return organizationBodyMono.flatMap(organizationBody ->
                organizationRepository.save(new Organization(null, organizationBody.getName(),
                        organizationBody.getCreatorUserId()))
                .doOnNext(organization -> LOG.info("saved organization {}", organization))
                .flatMap(organization->
                        Mono.just(new OrganizationUser
                                (null, organization.getId(), organization.getCreatorUserId(),
                                        null)).zipWith(Mono.just(organization)))
                .flatMap(objects -> organizationUserRepository.save(objects.getT1())
                        .doOnNext(organizationUser -> LOG.info("saved organizationUser {}", organizationUser))
                        .then(setDefaultOrganization(objects.getT2().getId(), objects.getT2().getCreatorUserId()))
                        .thenReturn(objects.getT2())));
    }

    @Override
    public Mono<Organization> updateOrganization(Mono<OrganizationBody> organizationBodyMono) {
        LOG.info("update application");

        return organizationBodyMono.flatMap(organizationBody ->
                organizationRepository.save(new Organization(organizationBody.getId(),
                        organizationBody.getName(), organizationBody.getCreatorUserId())));
    }

    @Override
    public Mono<String> deleteOrganization(UUID organizationId) {
        LOG.info("delete organization and organization users");
        return subdomainOrganizationRepository.deleteByOrganizationId(organizationId).
                then(userDefaultOrganizationRepository.deleteByOrganizationId(organizationId)).
                then(organizationUserRepository.deleteByOrganizationId(organizationId)).
                then(organizationPositionRepository.deleteByOrganizationId(organizationId)).
                then(organizationRepository.deleteById(organizationId)).
                thenReturn("organization deleted");
    }

    @Override
    public Mono<String> addOrganizationToSubdomain(String subdomain, UUID organizationId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("add organization {} to normalized subdomain {}", organizationId, normalizedSubdomain);

        return organizationRepository.findById(organizationId)
                .switchIfEmpty(Mono.error(new OrgException("No organization found with id")))
                .then(getOrCreateSubdomain(normalizedSubdomain))
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .existsBySubdomainIdAndOrganizationId(subdomainEntity.getId(), organizationId)
                        .flatMap(exists -> {
                            if (exists) {
                                return Mono.just("organization already exists for subdomain");
                            }
                            return subdomainOrganizationRepository.save(new SubdomainOrganization(null, subdomainEntity.getId(), organizationId))
                                    .thenReturn("organization added to subdomain");
                        }));
    }

    @Override
    public Mono<String> removeOrganizationFromSubdomain(String subdomain, UUID organizationId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("remove organization {} from normalized subdomain {}", organizationId, normalizedSubdomain);

        return subdomainRepository.findByHost(normalizedSubdomain)
                .switchIfEmpty(Mono.error(new OrgException("No subdomain found")))
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .deleteBySubdomainIdAndOrganizationId(subdomainEntity.getId(), organizationId))
                .thenReturn("organization removed from subdomain");
    }

    @Override
    public Mono<String> setDefaultOrganization(UUID organizationId, UUID userId) {
        LOG.info("set default organization {} for user {}", organizationId, userId);

        return organizationUserRepository.existsByOrganizationIdAndUserId(organizationId, userId)
                .flatMap(exists -> {
                    if (!exists) {
                        return Mono.error(new OrgException("No organization user association found"));
                    }
                    return userDefaultOrganizationRepository.findById(userId)
                            .flatMap(existingDefault -> {
                                if (organizationId.equals(existingDefault.getOrganizationId())) {
                                    return Mono.just(existingDefault);
                                }
                                return userDefaultOrganizationRepository.save(new UserDefaultOrganization(
                                        userId, organizationId, existingDefault.getCreated(),
                                        java.time.LocalDateTime.now(), false));
                            })
                            .switchIfEmpty(userDefaultOrganizationRepository.save(
                                    new UserDefaultOrganization(userId, organizationId, true)))
                            .thenReturn("default organization updated");
                });
    }

    @Override
    public Mono<UUID> getDefaultOrganizationIdBySubdomainAndUserId(String subdomain, UUID userId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        LOG.info("get default organization id for subdomain {} and user {}", normalizedSubdomain, userId);

        return userDefaultOrganizationRepository.findById(userId)
                .flatMap(userDefaultOrganization -> subdomainRepository.findByHost(normalizedSubdomain)
                        .flatMap(subdomainEntity -> subdomainOrganizationRepository.existsBySubdomainIdAndOrganizationId(
                                subdomainEntity.getId(), userDefaultOrganization.getOrganizationId()))
                        .filter(Boolean::booleanValue)
                        .map(ignored -> userDefaultOrganization.getOrganizationId()));
    }

    @Override
    public Mono<UUID> getDefaultOrganizationIdForUser(UUID userId) {
        LOG.info("get default organization id for user {}", userId);

        return userDefaultOrganizationRepository.findById(userId)
                .map(UserDefaultOrganization::getOrganizationId);
    }

    @Override
    public Mono<String> removeUserFromOrganization(UUID userId, UUID organizationId) {
        LOG.info("delete user {} and organization {} association", userId, organizationId);

        // Preserve OrgAdmin access and at least one organization member. Check both protections
        // before role cleanup so a rejected removal has no side effects.
        return memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)
                .flatMap(isOrgAdmin -> {
                    if (isOrgAdmin) {
                        LOG.warn("Rejected removal of OrgAdmin {} from organization {}", userId, organizationId);
                        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "An OrgAdmin cannot be removed from an organization"));
                    }
                    return organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId);
                })
                .flatMap(otherMemberCount -> {
                    if (otherMemberCount == 0) {
                        LOG.warn("Rejected removal of the last member {} from organization {}", userId, organizationId);
                        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "Cannot remove the last user from an organization"));
                    }

                    // Preserve membership if client-role cleanup fails. Other organizations' assignments are untouched.
                    return memberClientRoleCleanup.removeMemberClientRoles(organizationId, userId)
                            .then(Mono.defer(() -> userDefaultOrganizationRepository
                                    .deleteByUserIdAndOrganizationId(userId, organizationId)))
                            .then(Mono.defer(() -> organizationUserRepository
                                    .deleteByOrganizationIdAndUserId(organizationId, userId)))
                            .thenReturn("deleted by organizationId and userId");
                });
    }

    @Override
    public Mono<String> addUserToOrganization(OrganizationUserBody organizationUserBody) {
        LOG.info("create organization user");
        return organizationUserRepository.existsByOrganizationIdAndUserId(
                        organizationUserBody.getOrganizationId(), organizationUserBody.getUserId())
                .doOnNext(aBoolean -> LOG.info("exists by orgIdAndUserId already?: {}", aBoolean))
                .flatMap(exists -> {
                    if (exists) {
                        return Mono.just("user already exists in organization");
                    }
                    return validateSubdomainMembershipBoundary(organizationUserBody)
                            .then(enforceAddedUserLimit(organizationUserBody.getOrganizationId()))
                            .then(saveOrganizationUser(organizationUserBody));
                });

    }

    private Mono<Void> enforceAddedUserLimit(UUID organizationId) {
        return currentIssuer()
                .flatMap(issuer -> enforceAddedUserLimit(organizationId, issuer));
    }

    private Mono<Void> enforceAddedUserLimit(UUID organizationId, String issuer) {
        Integer maxTotalUsers = organizationUserLimitProperties.configuredMaxUsersForIssuer(issuer);
        if (maxTotalUsers != null) {
            return organizationUserRepository.countByOrganizationId(organizationId)
                    .flatMap(count -> {
                        if (count >= maxTotalUsers) {
                            LOG.warn("Organization member limit reached for organization {}", organizationId);
                            return Mono.error(new OrganizationMemberLimitException());
                        }
                        return Mono.empty();
                    });
        }
        return Mono.just(organizationUserLimitProperties.maxAddedUsersForIssuer(issuer))
                .zipWith(organizationRepository.findById(organizationId)
                .switchIfEmpty(Mono.error(new OrgException("No organization found with id " + organizationId))))
        .flatMap(objects -> {
            int maxAddedUsers = objects.getT1();
            Organization organization = objects.getT2();
            return organizationUserRepository.countByOrganizationIdAndUserIdNot(
                            organizationId, organization.getCreatorUserId())
                    .flatMap(addedUserCount -> {
                        LOG.info("organization {} has {} added users; maxAddedUsers {}",
                                organizationId, addedUserCount, maxAddedUsers);
                        if (addedUserCount >= maxAddedUsers) {
                            return Mono.error(new OrganizationMemberLimitException());
                        }
                        return Mono.empty();
                    });
        });
    }

    private Mono<String> currentIssuer() {
        return ReactiveSecurityContextHolder.getContext()
                .map(securityContext -> securityContext.getAuthentication())
                .filter(Objects::nonNull)
                .map(Authentication::getPrincipal)
                .filter(principal -> principal instanceof Jwt)
                .map(principal -> issuerFromJwt((Jwt) principal))
                .filter(StringUtils::hasText)
                .switchIfEmpty(Mono.error(new OrgException("issuer not found in security context")));
    }

    private String issuerFromJwt(Jwt jwt) {
        if (jwt.getIssuer() != null) {
            return jwt.getIssuer().toString();
        }
        String issuer = jwt.getClaimAsString("iss");
        return issuer == null ? "" : issuer;
    }

    @Override
    public Mono<Page<UUID>> getOrganizationUsers(UUID organizationId, Pageable pageable) {
        LOG.info("get users in organization");

        return organizationUserRepository.findByOrganizationId(organizationId, pageable)
                .map(OrganizationUser::getUserId)
                .collectList()
                .zipWith(organizationUserRepository.countByOrganizationId(organizationId))
                .map(objects -> new PageImpl<>(objects.getT1(), pageable, objects.getT2()));
    }

    @Override
    public Mono<List<UUID>> getOrganizationIdsForUser(UUID userId) {
        LOG.info("get organization ids for user {}", userId);

        return organizationUserRepository.findByUserId(userId)
                .map(OrganizationUser::getOrganizationId)
                .distinct()
                .collectList();
    }

    @Override
    public Mono<Boolean> userExistsInOrganization(UUID organizationId, UUID userId) {
        LOG.info("check if user-id {} exists in organization-id {}", userId, organizationId);

        return organizationUserRepository.existsByOrganizationIdAndUserId(organizationId, userId);
    }

    @Override
    public Mono<String> deleteOrganizationForUser(UUID organizationId, UUID userId) {
        LOG.info("delete organization membership for user {} in organization {}", userId, organizationId);
        return memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId)
                .flatMap(isOrgAdmin -> {
                    if (isOrgAdmin) {
                        LOG.warn("Rejected self-removal of OrgAdmin {} from organization {}", userId, organizationId);
                        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "An OrgAdmin cannot remove themselves from an organization"));
                    }
                    return organizationUserRepository.countByOrganizationIdAndUserIdNot(organizationId, userId);
                })
                .flatMap(otherMemberCount -> {
                    if (otherMemberCount == 0) {
                        LOG.warn("Rejected self-removal of the last member {} from organization {}", userId, organizationId);
                        return Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "Cannot remove yourself as the last user from an organization"));
                    }

                    return userDefaultOrganizationRepository.deleteByUserIdAndOrganizationId(userId, organizationId)
                            .then(organizationUserRepository.deleteByOrganizationIdAndUserId(organizationId, userId))
                            .thenReturn("organization user association deleted only");
                });
    }

    private Flux<Organization> findOrganizationsByMappedSubdomain(String subdomain) {
        return findOrganizationIdsByMappedSubdomain(subdomain)
                .concatMap(organizationRepository::findById);
    }

    private Flux<UUID> findOrganizationIdsByMappedSubdomain(String subdomain) {
        if (subdomain == null || subdomain.isEmpty()) {
            return Flux.empty();
        }
        return subdomainRepository.findByHost(subdomain)
                .flatMapMany(subdomainEntity -> subdomainOrganizationRepository
                        .findBySubdomainIdOrderByCreatedAsc(subdomainEntity.getId()))
                .map(SubdomainOrganization::getOrganizationId);
    }

    private Mono<Subdomain> getOrCreateSubdomain(String subdomain) {
        if (subdomain == null || subdomain.isEmpty()) {
            return Mono.error(new IllegalArgumentException("subdomain is required"));
        }
        return subdomainRepository.findByHost(subdomain)
                .switchIfEmpty(subdomainRepository.save(new Subdomain(null, subdomain)));
    }

    private Mono<Void> validateSubdomainMembershipBoundary(OrganizationUserBody organizationUserBody) {
        if (!organizationUserBody.isRestrictToSubdomain()) {
            return Mono.empty();
        }

        String normalizedSubdomain = normalizeSubdomain(organizationUserBody.getSubdomain());
        if (normalizedSubdomain == null || normalizedSubdomain.isEmpty()) {
            return Mono.error(new IllegalArgumentException("subdomain is required when restricting subdomain membership"));
        }

        return validateOrganizationMappedToSubdomain(normalizedSubdomain, organizationUserBody.getOrganizationId())
                .flatMap(subdomainEntity -> userHasMembershipInDifferentSubdomain(
                        organizationUserBody.getUserId(), subdomainEntity.getId()));
    }

    private Mono<Subdomain> validateOrganizationMappedToSubdomain(String subdomain, UUID organizationId) {
        String normalizedSubdomain = normalizeSubdomain(subdomain);
        if (normalizedSubdomain == null || normalizedSubdomain.isEmpty()) {
            return Mono.error(new IllegalArgumentException("subdomain is required"));
        }

        return subdomainRepository.findByHost(normalizedSubdomain)
                .switchIfEmpty(Mono.error(new OrgException("No subdomain found")))
                .flatMap(subdomainEntity -> subdomainOrganizationRepository
                        .existsBySubdomainIdAndOrganizationId(subdomainEntity.getId(), organizationId)
                        .flatMap(mappedToTargetSubdomain -> {
                            if (!mappedToTargetSubdomain) {
                                return Mono.error(new OrgException("organization is not mapped to subdomain"));
                            }
                            return Mono.just(subdomainEntity);
                        }));
    }

    private Mono<Void> userHasMembershipInDifferentSubdomain(UUID userId, UUID targetSubdomainId) {
        return organizationUserRepository.findByUserId(userId)
                .concatMap(organizationUser -> subdomainOrganizationRepository.findByOrganizationId(organizationUser.getOrganizationId()))
                .map(SubdomainOrganization::getSubdomainId)
                .any(subdomainId -> !subdomainId.equals(targetSubdomainId))
                .flatMap(hasDifferentSubdomainMembership -> {
                    if (hasDifferentSubdomainMembership) {
                        return Mono.error(new OrgException("user belongs to a different subdomain"));
                    }
                    return Mono.empty();
                });
    }

    private Mono<String> saveOrganizationUser(OrganizationUserBody organizationUserBody) {
        OrganizationUser organizationUser = new OrganizationUser(
                null,
                organizationUserBody.getOrganizationId(),
                organizationUserBody.getUserId(),
                organizationUserBody.getPositionId());
        return organizationUserRepository.save(organizationUser)
                .thenReturn("added user to organization");
    }

    private String normalizeSubdomain(String subdomain) {
        return subdomain == null ? null : subdomain.trim().toLowerCase(Locale.ROOT);
    }

}
