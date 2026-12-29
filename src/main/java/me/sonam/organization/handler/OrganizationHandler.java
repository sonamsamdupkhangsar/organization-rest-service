package me.sonam.organization.handler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrganizationHandler implements Handler {
    private static final Logger LOG = LoggerFactory.getLogger(OrganizationHandler.class);

    @Autowired
    private OrganizationBehavior organizationBehavior;
    @Autowired
    private PositionManager manageOrganizePosition;

    public Mono<ServerResponse> getOrganizationsByOwnerId(ServerRequest serverRequest) {
        LOG.info("get organizations");
        Pageable pageable = Util.getPageable(serverRequest);

        return organizationBehavior.getOrganizationsByOwnerId(UUID.fromString(serverRequest.pathVariable("ownerId")), pageable)
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("get organizations call failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> getOrganizationById(ServerRequest serverRequest) {
        LOG.info("get organization by id");

        return organizationBehavior.getOrganizationById(UUID.fromString(serverRequest.pathVariable("id")))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("get organization by id failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getSubdomainByHost(ServerRequest serverRequest) {
        LOG.info("get subdomain by host");

        return organizationBehavior.getSubdomainByHost(serverRequest.pathVariable("subdomain"))
                .flatMap(subdomain -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(subdomain))
                .onErrorResume(throwable -> {
                    LOG.error("get subdomain by host failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getOrganizationBySubdomain(ServerRequest serverRequest) {
        LOG.info("get organization by subdomain");

        return organizationBehavior.getOrganizationBySubdomain(serverRequest.pathVariable("subdomain"))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("get organization by subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getOrganizationsBySubdomain(ServerRequest serverRequest) {
        LOG.info("get organizations by subdomain");
        Pageable pageable = Util.getPageable(serverRequest);

        return organizationBehavior.getOrganizationsBySubdomain(serverRequest.pathVariable("subdomain"), pageable)
                .flatMap(organizations -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(organizations))
                .onErrorResume(throwable -> {
                    LOG.error("get organizations by subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getUsersBySubdomain(ServerRequest serverRequest) {
        LOG.info("get users by subdomain");
        Pageable pageable = Util.getPageable(serverRequest);

        return organizationBehavior.getUsersBySubdomain(serverRequest.pathVariable("subdomain"), pageable)
                .flatMap(users -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(users))
                .onErrorResume(throwable -> {
                    LOG.error("get users by subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> userExistsInSubdomainOrganization(ServerRequest serverRequest) {
        LOG.info("check user exists in subdomain organization");

        return organizationBehavior.userExistsInSubdomainOrganization(
                        serverRequest.pathVariable("subdomain"),
                        UUID.fromString(serverRequest.pathVariable("userId")),
                        UUID.fromString(serverRequest.pathVariable("organizationId")))
                .flatMap(exists -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", exists)))
                .onErrorResume(throwable -> {
                    LOG.error("check user exists in subdomain organization failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> organizationExistsInSubdomain(ServerRequest serverRequest) {
        LOG.info("check organization exists in subdomain");

        return organizationBehavior.organizationExistsInSubdomain(
                        serverRequest.pathVariable("subdomain"),
                        UUID.fromString(serverRequest.pathVariable("organizationId")))
                .flatMap(exists -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", exists)))
                .onErrorResume(throwable -> {
                    LOG.error("check organization exists in subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> setDefaultOrganization(ServerRequest serverRequest) {
        UUID organizationId = UUID.fromString(serverRequest.pathVariable("id"));
        UUID userId = UUID.fromString(serverRequest.pathVariable("userId"));

        LOG.info("set default organization {} for user {}", organizationId, userId);

        return organizationBehavior.setDefaultOrganization(organizationId, userId)
                .flatMap(message -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", message)))
                .onErrorResume(throwable -> {
                    LOG.error("set default organization failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getDefaultOrganizationIdBySubdomainAndUserId(ServerRequest serverRequest) {
        String subdomain = serverRequest.pathVariable("subdomain");
        UUID userId = UUID.fromString(serverRequest.pathVariable("userId"));

        LOG.info("get default organization id by subdomain {} and user {}", subdomain, userId);

        return organizationBehavior.getDefaultOrganizationIdBySubdomainAndUserId(subdomain, userId)
                .flatMap(organizationId -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", organizationId)))
                .switchIfEmpty(ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Collections.singletonMap("message", null)))
                .onErrorResume(throwable -> {
                    LOG.error("get default organization id by subdomain and user failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getDefaultOrganizationIdForUser(ServerRequest serverRequest) {
        UUID userId = UUID.fromString(serverRequest.pathVariable("userId"));

        LOG.info("get default organization id for user {}", userId);

        return organizationBehavior.getDefaultOrganizationIdForUser(userId)
                .flatMap(organizationId -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", organizationId)))
                .switchIfEmpty(ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Collections.singletonMap("message", null)))
                .onErrorResume(throwable -> {
                    LOG.error("get default organization id for user failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> getOrganizationByIds(ServerRequest serverRequest) {
        LOG.info("get organization by list of ids");

        return serverRequest.bodyToMono(new ParameterizedTypeReference<List<UUID>>() {})
                .flatMap(uuids -> organizationBehavior.getOrganizationByIds(uuids))
                .doOnNext(organizationList -> LOG.info("orgList: {}", organizationList))
                .flatMap(organizationList -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(organizationList))
                .onErrorResume(throwable -> {
                    LOG.error("get organization by ids failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> createOrganization(ServerRequest serverRequest) {
        LOG.info("create organization");

        return organizationBehavior.createOrganization(serverRequest.bodyToMono(OrganizationBody.class))
                .flatMap(organization -> ServerResponse.created(URI.create("/organizations/" + organization.getId())).contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(organization))
                .onErrorResume(throwable -> {
                    LOG.error("create organization failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> updateOrganization(ServerRequest serverRequest) {
        LOG.info("update organization");
        //allow if user is admin

        return organizationBehavior.updateOrganization(serverRequest.bodyToMono(OrganizationBody.class))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("update organization failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> deleteOrganization(ServerRequest serverRequest) {
        LOG.info("delete organization");

        return organizationBehavior.deleteOrganization(UUID.fromString(serverRequest.pathVariable("id")))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("delete organization failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> addOrganizationToSubdomain(ServerRequest serverRequest) {
        String subdomain = serverRequest.pathVariable("subdomain");
        UUID organizationId = UUID.fromString(serverRequest.pathVariable("organizationId"));
        LOG.info("add organization {} to subdomain {}", organizationId, subdomain);

        return organizationBehavior.addOrganizationToSubdomain(subdomain, organizationId)
                .flatMap(message -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", message)))
                .onErrorResume(throwable -> {
                    LOG.error("add organization to subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> removeOrganizationFromSubdomain(ServerRequest serverRequest) {
        String subdomain = serverRequest.pathVariable("subdomain");
        UUID organizationId = UUID.fromString(serverRequest.pathVariable("organizationId"));
        LOG.info("remove organization {} from subdomain {}", organizationId, subdomain);

        return organizationBehavior.removeOrganizationFromSubdomain(subdomain, organizationId)
                .flatMap(message -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", message)))
                .onErrorResume(throwable -> {
                    LOG.error("remove organization from subdomain failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> addUserToOrganization(ServerRequest serverRequest) {
        LOG.info("add user to organization");

        return serverRequest.bodyToMono(OrganizationUserBody.class).flatMap(organizationUserBody ->
                organizationBehavior.addUserToOrganization(organizationUserBody))
                        .flatMap(s -> {
                            LOG.info("added user to organization: {}",s);
                            return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("message", s));
                        })
                        .onErrorResume(throwable -> {
                            LOG.error("add user to organization failed: {}", throwable.getMessage());
                            if (throwable instanceof OrganizationMemberLimitException) {
                                return ServerResponse.status(409).contentType(MediaType.APPLICATION_JSON)
                                        .bodyValue(Map.of("code", OrganizationMemberLimitException.CODE,
                                                "error", "Organization member limit reached (including the owner)"));
                            }
                            return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                                    .bodyValue(Map.of("error", throwable.getMessage()));
                        });
    }

    @Override
    public Mono<ServerResponse> removeUserFromOrganization(ServerRequest serverRequest) {
        LOG.info("remove user from organization");
        final UUID organizationId = UUID.fromString(serverRequest.pathVariable("id"));
        final UUID userId = UUID.fromString(serverRequest.pathVariable("userId"));

        return organizationBehavior.removeUserFromOrganization(userId, organizationId)
                .flatMap(s -> {
                    LOG.info("removed user from organization: {}", s);
                    return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("message", s));
                })
                .onErrorResume(throwable -> {
                    LOG.error("remove user from organization failed: {}", throwable.getMessage());
                    if (throwable instanceof ResponseStatusException exception) {
                        String reason = exception.getReason() == null
                                ? "Unable to remove user from organization" : exception.getReason();
                        String code = reason.startsWith("An OrgAdmin")
                                ? "ORG_ADMIN_CANNOT_BE_REMOVED"
                                : reason.startsWith("Cannot remove the last user")
                                ? "LAST_ORGANIZATION_MEMBER"
                                : "ORGANIZATION_MEMBER_REMOVAL_REJECTED";
                        return ServerResponse.status(exception.getStatusCode()).contentType(MediaType.APPLICATION_JSON)
                                .bodyValue(Map.of("code", code, "error", reason));
                    }
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> getOrganizationUsers(ServerRequest serverRequest) {
        LOG.info("get organization user");

        Pageable pageable = Util.getPageable(serverRequest);

        return organizationBehavior.getOrganizationUsers(UUID.fromString(serverRequest.pathVariable("id")), pageable)
                .flatMap(s -> {
                    LOG.info("response: {}", s.getContent());
                    return ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s);
                })
                .onErrorResume(throwable -> {
                    LOG.error("get organization user call failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getOrganizationIdsForUser(ServerRequest serverRequest) {
        final UUID userId = UUID.fromString(serverRequest.pathVariable("userId"));
        LOG.info("get organization ids for user {}", userId);

        return organizationBehavior.getOrganizationIdsForUser(userId)
                .flatMap(organizationIds -> ServerResponse.ok()
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(organizationIds))
                .onErrorResume(throwable -> {
                    LOG.error("get organization ids for user failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> createOrganizationPosition(ServerRequest serverRequest) {
        LOG.info("create position");

        return manageOrganizePosition.createOrganizationPosition(serverRequest.bodyToMono(Map.class))
                .flatMap(id -> ServerResponse.created(URI.create("/organizations/" + serverRequest
                                .pathVariable("id") + "/positions" + id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("id", id,"message", "created position with id:" + id)))
                .onErrorResume(throwable -> {
                    LOG.error("create position failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    public Mono<ServerResponse> updatePosition(ServerRequest serverRequest) {
        LOG.info("update organization user");

        return manageOrganizePosition.updatePosition(serverRequest.bodyToMono(Map.class))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("message", s)))
                .onErrorResume(throwable -> {
                    LOG.error("update position failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getOrganizationPositions(ServerRequest serverRequest) {
        LOG.info("get organization positions");
        Pageable pageable = Util.getPageable(serverRequest);

        return manageOrganizePosition.getPositions(pageable)
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("get positions call failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> deletePosition(ServerRequest serverRequest) {
        LOG.info("delete position");

        return manageOrganizePosition.deletePosition(UUID.fromString(serverRequest.pathVariable("positionId")),
                        UUID.fromString(serverRequest.pathVariable("id")))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("message", s)))
                .onErrorResume(throwable -> {
                    LOG.error("delete position failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> getPositionById(ServerRequest serverRequest) {
        LOG.info("get position by id");

        return manageOrganizePosition.getPositionById(UUID.fromString(serverRequest.pathVariable("positionId")))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(s))
                .onErrorResume(throwable -> {
                    LOG.error("get position by id failed: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    @Override
    public Mono<ServerResponse> userExistsInOrganization(ServerRequest serverRequest) {
        LOG.info("check if user exists in organization");

        return organizationBehavior.userExistsInOrganization(
                UUID.fromString(serverRequest.pathVariable("id")),
                        UUID.fromString(serverRequest.pathVariable("userId"))
                        )
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("message", s)))
                .onErrorResume(throwable -> {
                    LOG.error("user does not exist in organization: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }

    /**
     * delete organization info for logged-in user, part of delete my info
     * @param serverRequest
     * @return
     */
    @Override
    public Mono<ServerResponse> deleteUserOrganizationData(ServerRequest serverRequest) {
        String uuidString = serverRequest.pathVariable("organizationId");
        LOG.info("delete organization information for user with organizationId: {}", uuidString);
        UUID organizationId = UUID.fromString(uuidString);
        return Mono.just(serverRequest.pathVariable("userId"))
                .map(UUID::fromString)
                .flatMap(userId -> organizationBehavior.deleteOrganizationForUser(organizationId, userId))
                .doOnNext(s -> LOG.info("got response: {}",s))
                .flatMap(s -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("message", s)))
                .onErrorResume(ResponseStatusException.class, exception -> {
                    LOG.warn("Unable to remove user {} from organization {}: {}", serverRequest.pathVariable("userId"),
                            organizationId, exception.getReason());
                    return ServerResponse.status(exception.getStatusCode())
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", exception.getReason() == null
                                    ? "Unable to remove user from organization" : exception.getReason()));
                })
                .onErrorResume(throwable -> {
                    LOG.error("user does not exist in organization: {}", throwable.getMessage());
                    return ServerResponse.badRequest().contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(Map.of("error", throwable.getMessage()));
                });
    }
}
