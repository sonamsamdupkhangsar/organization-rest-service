package me.sonam.organization;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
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
import org.junit.Before;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.ApplicationContext;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.*;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;
import static org.springframework.web.reactive.function.client.ExchangeFilterFunctions.basicAuthentication;

/**
 * this will test the organization create, update and add users to organization
 */
@AutoConfigureWebTestClient
@EnableAutoConfiguration
@ExtendWith(SpringExtension.class)
@SpringBootTest( classes = Application.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ExtendWith(MockitoExtension.class)
public class OrganizationRestServiceTest {
    private static final Logger LOG = LoggerFactory.getLogger(OrganizationRestServiceTest.class);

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
    private WebTestClient webTestClient;

    @MockitoBean
    ReactiveJwtDecoder jwtDecoder;

    @MockitoBean
    private me.sonam.organization.handler.service.MemberClientRoleCleanup memberClientRoleCleanup;

    @Before
    public void setUp() {
        LOG.info("setup mock");
        MockitoAnnotations.openMocks(this);
    }

    @AfterEach
    public void deleteALl() {
        organizationRepository.deleteAll().subscribe(unused -> LOG.info("deleted all organizations"));
        organizationUserRepository.deleteAll().subscribe(unused -> LOG.info("deleted all organization users"));
        userDefaultOrganizationRepository.deleteAll().subscribe(unused -> LOG.info("deleted all user default organizations"));
        subdomainOrganizationRepository.deleteAll().subscribe(unused -> LOG.info("deleted all subdomain organizations"));
        subdomainRepository.deleteAll().subscribe(unused -> LOG.info("deleted all subdomains"));
    }

    private Organization createOrganization(UUID creatorId, String organizationName, Jwt jwt) {
        OrganizationBody organizationBody = new OrganizationBody(null, organizationName, creatorId, null);
        EntityExchangeResult<Organization> organizationEntityExchangeResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .post().uri("/organizations").headers(addJwt(jwt)).bodyValue(organizationBody)
                .exchange().expectStatus().isCreated().expectBody(Organization.class).returnResult();

        assertThat(organizationEntityExchangeResult.getResponseBody()).isNotNull();
        assertThat(organizationEntityExchangeResult.getResponseBody().getId()).isNotNull();
        assertThat(organizationEntityExchangeResult.getResponseBody().getName()).isEqualTo(organizationName);
        assertThat(organizationEntityExchangeResult.getResponseBody().getCreatorUserId()).isEqualTo(creatorId);

        return organizationEntityExchangeResult.getResponseBody();
    }

    private Organization updateOrganization(Organization organization, Jwt jwt) {
        OrganizationBody organizationBody = new OrganizationBody(organization.getId(), "New Name", organization.getCreatorUserId(), null);
        EntityExchangeResult<Organization> organizationEntityExchangeResult = webTestClient.
                mutateWith(mockJwt().jwt(jwt)).put().uri("/organizations").headers(addJwt(jwt)).bodyValue(organizationBody)
                .exchange().expectStatus().isOk().expectBody(Organization.class).returnResult();

        Organization updatedOrganization = organizationEntityExchangeResult.getResponseBody();

        LOG.info("result from update: {}", organization);
        assertThat(updatedOrganization).isNotNull();
        assertThat(updatedOrganization.getCreatorUserId()).isEqualTo(organization.getCreatorUserId());
        assertThat(updatedOrganization.getName()).isEqualTo("New Name");

        return updatedOrganization;
    }

    private void addUserToOrganization(UUID organizationId, UUID userId, Jwt jwt, UUID positionId) {
        LOG.info("add user to organization");

        webTestClient.mutateWith(mockJwt().jwt(jwt)).post().uri("/organizations/users").bodyValue(new OrganizationUserBody(null, organizationId, userId, positionId))
                .headers(addJwt(jwt))
                .exchange().expectStatus().isOk().expectBody(Map.class).isEqualTo(Map.of("message", "added user to organization"));
    }

    private void addOrganizationToSubdomain(String subdomain, UUID organizationId, Jwt jwt) {
        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .post()
                .uri("/organizations/subdomain/" + subdomain + "/organizations/" + organizationId)
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", "organization added to subdomain"));
    }

    private void removeUserFromOrganization(UUID organizationId, UUID userId, Jwt jwt) {
        when(memberClientRoleCleanup.isOrganizationAdmin(organizationId, userId))
                .thenReturn(Mono.just(false));
        when(memberClientRoleCleanup.removeMemberClientRoles(organizationId, userId))
                .thenReturn(Mono.empty());
        LOG.info("remove user from organization");
        webTestClient.mutateWith(mockJwt().jwt(jwt)).delete().uri("/organizations/"+organizationId+"/users/"+userId)
                .headers(addJwt(jwt))
                .exchange().expectStatus().isOk().expectBody(Map.class).isEqualTo(Map.of("message", "deleted by organizationId and userId"));
    }

    private void getOrganizationUsers(List<UUID> userIdList, Organization organization, Jwt jwt) {
        LOG.info("get applications by id and all users in it, which should give 4 applicationUsers");

        EntityExchangeResult<RestPage<UUID>> entityExchangeResult = webTestClient
                .mutateWith(mockJwt().jwt(jwt)).get().uri("/organizations/"+organization.getId()+"/users")
                .headers(addJwt(jwt))
                .exchange().expectStatus().isOk().expectBody(new ParameterizedTypeReference<RestPage<UUID>>() {}).returnResult();

        RestPage<UUID> restPage = entityExchangeResult.getResponseBody();

        assertThat(restPage).isNotNull();
        LOG.info("uuid in restPage: {}", restPage.content());

        LOG.info("assert that only application user exists");
        assertThat(restPage.content().size()).isEqualTo(userIdList.size()); //plus 1 for the creator as there will be a organization user association when created

        assertThat(restPage.content().containsAll(userIdList)).isTrue();
    }

    @Test
    public void createOrganizationAndUpdateAndAddOrganizationUsers() {
        LOG.info("create organization");
        UUID creatorId = UUID.randomUUID();
        final String authenticationId = "sonam";
        Jwt jwt = jwt(authenticationId);
        when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

        Organization organization = createOrganization(creatorId, "Baggy Pants Company", jwt);

        updateOrganization(organization, jwt);

        UUID userId1 = UUID.randomUUID();
        UUID userId2 = UUID.randomUUID();
        UUID userId3 = UUID.randomUUID();
        LOG.info("userId1: {}, userId2: {}, userId3: {}", userId1, userId2, userId3);

        UUID vpPosition = UUID.randomUUID();
        UUID salesPosition = UUID.randomUUID();
        UUID croPosition = UUID.randomUUID();

        addUserToOrganization(organization.getId(), userId1, jwt, vpPosition);
        addUserToOrganization(organization.getId(), userId2, jwt, salesPosition);
        addUserToOrganization(organization.getId(), userId3, jwt, croPosition);


        getOrganizationUsers(List.of(creatorId, userId1, userId2, userId3), organization, jwt);

        removeUserFromOrganization(organization.getId(), userId1, jwt);
        removeUserFromOrganization(organization.getId(), userId2, jwt);
        removeUserFromOrganization(organization.getId(), userId3, jwt);

        getOrganizationUsers(List.of(creatorId), organization, jwt);
    }

    @Test
    public void shouldAllowAddingUserToDifferentOrganization() {
        UUID creatorId = UUID.randomUUID();
        Jwt jwt = jwt("sonam", creatorId);
        when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

        Organization firstOrganization = createOrganization(creatorId, "Business One", jwt);
        Organization secondOrganization = createOrganization(creatorId, "Business Two", jwt);

        UUID sharedUserId = UUID.randomUUID();
        addUserToOrganization(firstOrganization.getId(), sharedUserId, jwt, null);

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .post()
                .uri("/organizations/users")
                .bodyValue(new OrganizationUserBody(null, secondOrganization.getId(), sharedUserId, null))
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .value(body -> assertThat(body.get("message")).isEqualTo("added user to organization"));

        StepVerifier.create(organizationUserRepository.countByOrganizationId(firstOrganization.getId()))
                .assertNext(count -> assertThat(count).isEqualTo(2))
                .verifyComplete();

        StepVerifier.create(organizationUserRepository.countByOrganizationId(secondOrganization.getId()))
                .assertNext(count -> assertThat(count).isEqualTo(2))
                .verifyComplete();
    }

    @Test
    public void shouldRejectAddingUserToDifferentSubdomainWhenRestricted() {
        UUID creatorId = UUID.randomUUID();
        Jwt jwt = jwt("sonam", creatorId);
        when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

        Organization businessOneOrganization = createOrganization(creatorId, "Business One", jwt);
        Organization businessTwoOrganization = createOrganization(creatorId, "Business Two", jwt);

        String businessOneSubdomain = "business1.openissuer.com";
        String businessTwoSubdomain = "business2.openissuer.com";

        addOrganizationToSubdomain(businessOneSubdomain, businessOneOrganization.getId(), jwt);
        addOrganizationToSubdomain(businessTwoSubdomain, businessTwoOrganization.getId(), jwt);

        UUID sharedUserId = UUID.randomUUID();
        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .post()
                .uri("/organizations/users")
                .bodyValue(new OrganizationUserBody(null, businessOneOrganization.getId(), sharedUserId, null,
                        businessOneSubdomain, true))
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .value(body -> assertThat(body.get("message")).isEqualTo("added user to organization"));

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .post()
                .uri("/organizations/users")
                .bodyValue(new OrganizationUserBody(null, businessTwoOrganization.getId(), sharedUserId, null,
                        businessTwoSubdomain, true))
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody(Map.class)
                .value(body -> assertThat(body.get("error")).isEqualTo("user belongs to a different subdomain"));

        StepVerifier.create(organizationUserRepository.countByOrganizationId(businessOneOrganization.getId()))
                .assertNext(count -> assertThat(count).isEqualTo(2))
                .verifyComplete();

        StepVerifier.create(organizationUserRepository.countByOrganizationId(businessTwoOrganization.getId()))
                .assertNext(count -> assertThat(count).isEqualTo(1))
                .verifyComplete();
    }

    @Test
    public void shouldAllowMultipleOrganizationsForOneSubdomain() {
        UUID creatorId = UUID.randomUUID();
        Jwt jwt = jwt("sonam", creatorId);
        when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));

        Organization firstOrganization = createOrganization(creatorId, "Free One", jwt);
        Organization secondOrganization = createOrganization(creatorId, "Free Two", jwt);

        String subdomain = "free.openissuer.com";
        addOrganizationToSubdomain(subdomain, firstOrganization.getId(), jwt);
        addOrganizationToSubdomain(subdomain, secondOrganization.getId(), jwt);

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/organizations/" + firstOrganization.getId()
                        + "/exists")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", true));

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/organizations/" + UUID.randomUUID()
                        + "/exists")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", false));

        EntityExchangeResult<RestPage<Organization>> result = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/organizations?page=0&size=1")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<RestPage<Organization>>() {})
                .returnResult();

        assertThat(result.getResponseBody()).isNotNull();
        assertThat(result.getResponseBody().content())
                .extracting(Organization::getId)
                .containsExactly(firstOrganization.getId());
        assertThat(result.getResponseBody().totalElements()).isEqualTo(2);
        assertThat(result.getResponseBody().totalPages()).isEqualTo(2);

        EntityExchangeResult<RestPage<SubdomainOrganizationUser>> usersResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/users?page=0&size=1")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<RestPage<SubdomainOrganizationUser>>() {})
                .returnResult();

        assertThat(usersResult.getResponseBody()).isNotNull();
        assertThat(usersResult.getResponseBody().content()).hasSize(1);
        assertThat(usersResult.getResponseBody().content().getFirst().userId()).isEqualTo(creatorId);
        assertThat(usersResult.getResponseBody().content().getFirst().organizationId()).isEqualTo(firstOrganization.getId());
        assertThat(usersResult.getResponseBody().content().getFirst().organizationName()).isEqualTo(firstOrganization.getName());
        assertThat(usersResult.getResponseBody().totalElements()).isEqualTo(2);
        assertThat(usersResult.getResponseBody().totalPages()).isEqualTo(2);

        EntityExchangeResult<Organization> singleResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain)
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Organization.class)
                .returnResult();

        assertThat(singleResult.getResponseBody()).isNotNull();
        assertThat(singleResult.getResponseBody().getId()).isEqualTo(firstOrganization.getId());

        EntityExchangeResult<Subdomain> subdomainResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomains/" + subdomain)
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Subdomain.class)
                .returnResult();

        assertThat(subdomainResult.getResponseBody()).isNotNull();
        assertThat(subdomainResult.getResponseBody().getHost()).isEqualTo(subdomain);
        assertThat(subdomainResult.getResponseBody().getId()).isNotNull();

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/users/" + creatorId + "/organizations/" + secondOrganization.getId())
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", true));

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/users/" + UUID.randomUUID() + "/organizations/" + secondOrganization.getId())
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", false));

        EntityExchangeResult<Map> defaultOrganizationResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/users/" + creatorId + "/default-organization-id")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult();

        assertThat(defaultOrganizationResult.getResponseBody()).isNotNull();
        assertThat(defaultOrganizationResult.getResponseBody().get("message").toString())
                .isEqualTo(secondOrganization.getId().toString());

        EntityExchangeResult<Map> globalDefaultOrganizationResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/users/" + creatorId + "/default-organization-id")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult();

        assertThat(globalDefaultOrganizationResult.getResponseBody()).isNotNull();
        assertThat(globalDefaultOrganizationResult.getResponseBody().get("message").toString())
                .isEqualTo(secondOrganization.getId().toString());

        webTestClient.mutateWith(mockJwt().jwt(jwt))
                .put()
                .uri("/organizations/" + firstOrganization.getId() + "/users/" + creatorId + "/default")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .isEqualTo(Map.of("message", "default organization updated"));

        defaultOrganizationResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .get()
                .uri("/organizations/subdomain/" + subdomain + "/users/" + creatorId + "/default-organization-id")
                .headers(addJwt(jwt))
                .exchange()
                .expectStatus().isOk()
                .expectBody(Map.class)
                .returnResult();

        assertThat(defaultOrganizationResult.getResponseBody()).isNotNull();
        assertThat(defaultOrganizationResult.getResponseBody().get("message").toString())
                .isEqualTo(firstOrganization.getId().toString());
    }

    @Autowired
    ApplicationContext context;

    @org.junit.jupiter.api.BeforeEach
    public void setup() {
        this.webTestClient = WebTestClient
                .bindToApplicationContext(this.context)
                // add Spring Security test Support
                .apply(springSecurity())
                .configureClient()
                .filter(basicAuthentication("user", "password"))
                .build();
    }
    @Test
    public void deleteMyOrganizations() {
        LOG.info("This test is to delete organization and ensure the associated position and user are deleted also");
        UUID creatorId = UUID.randomUUID();
        final String authenticationId = "sonam";
        Jwt jwt = jwt(authenticationId, creatorId);
       // when(this.jwtDecoder.decode(anyString())).thenReturn(Mono.just(jwt));
        final String organizationName = "Baggy Pants Company";

        LOG.info("Create organization");
        Organization organization = createOrganization(creatorId, organizationName, jwt);

        updateOrganization(organization, jwt);

        UUID userId1 = UUID.randomUUID();
        UUID userId2 = UUID.randomUUID();
        UUID userId3 = UUID.randomUUID();
        LOG.info("userId1: {}, userId2: {}, userId3: {}", userId1, userId2, userId3);

        UUID vpPosition = UUID.randomUUID();
        UUID salesPosition = UUID.randomUUID();
        UUID croPosition = UUID.randomUUID();


        LOG.info("create OrganizationPositions");
        createOrganizationPosition(jwt, organization.getId(), "VP");
        createOrganizationPosition(jwt, organization.getId(), "sales");
        createOrganizationPosition(jwt, organization.getId(), "CRO");

        LOG.info("associate the organizationPosition to users, which will store in OrganizationUser (orgId, postionId, userId) table");
        addUserToOrganization(organization.getId(), userId1, jwt, vpPosition);
        addUserToOrganization(organization.getId(), userId2, jwt, salesPosition);
        addUserToOrganization(organization.getId(), userId3, jwt, croPosition);

        LOG.info("call delete my organization");
        deleteMyOrganizationCall(jwt, creatorId, organization.getId());

    }

    //test my organization deletion -- part of delete my info
    @Test
    public void deleteMyOrganizationWith1UserAssociation() {
        UUID userId = UUID.randomUUID();
        final String authenticationId = "sonam";
        Jwt jwt = jwt(authenticationId, userId);

        Organization organization = new Organization(null, "My good dog food compay", userId);
        organizationRepository.save(organization).subscribe();
        assertThat(organization.getId()).isNotNull();
        when(memberClientRoleCleanup.isOrganizationAdmin(organization.getId(), userId)).thenReturn(Mono.just(false));

        OrganizationUser organizationUser = new OrganizationUser(null, organization.getId(), userId, null);
        organizationUserRepository.save(organizationUser).subscribe();

        webTestClient.mutateWith(mockJwt().jwt(jwt)).delete()
                .uri("/organizations/" + organization.getId() + "/users/" + userId + "/data")
                .headers(addJwt(jwt))
                .exchange().expectStatus().isEqualTo(HttpStatus.CONFLICT);

        StepVerifier.create(organizationRepository.findById(organization.getId()))
                .assertNext(found -> assertThat(found.getId()).isEqualTo(organization.getId())).verifyComplete();
        StepVerifier.create(organizationUserRepository.countByOrganizationId(organization.getId()))
                .assertNext(count -> assertThat(count).isEqualTo(1)).verifyComplete();
    }

    //this is to test the organization is not deleted but just the organization-user association only.
    @Test
    public void deleteMyOrganizationWith3UserAssociation() {
        UUID userId = UUID.randomUUID();
        final String authenticationId = "sonam";
        Jwt jwt = jwt(authenticationId, userId);

        Organization organization = new Organization(null, "My good dog food compay", userId);
        organizationRepository.save(organization).subscribe();
        assertThat(organization.getId()).isNotNull();
        when(memberClientRoleCleanup.isOrganizationAdmin(organization.getId(), userId)).thenReturn(Mono.just(false));

        OrganizationUser organizationUser = new OrganizationUser(null, organization.getId(), userId, null);
        organizationUserRepository.save(organizationUser).subscribe();

        organizationUser = new OrganizationUser(null, organization.getId(), UUID.randomUUID(), null);
        organizationUserRepository.save(organizationUser).subscribe();

        organizationUser = new OrganizationUser(null, organization.getId(), UUID.randomUUID(), null);
        organizationUserRepository.save(organizationUser).subscribe();

        webTestClient.mutateWith(mockJwt().jwt(jwt)).delete()
                .uri("/organizations/" + organization.getId() + "/users/" + userId + "/data")
                .headers(addJwt(jwt))
                .exchange().expectStatus().isOk().expectBody(Map.class).isEqualTo(Map.of("message", "organization user association deleted only"));

        StepVerifier.create(organizationRepository.findById(organization.getId())).assertNext(organization1 -> {
            assertThat(organization1.getId()).isEqualTo(organization.getId());
        }).verifyComplete();

        StepVerifier.create(organizationUserRepository.countByOrganizationId(organization.getId())).
                assertNext(aLong -> assertThat(aLong).isEqualTo(2)).verifyComplete();
    }

    // this test is for retrieving organizations by a list of ids
    @Test
    public void getOrganizationByIdsIn() {
        UUID userId = UUID.randomUUID();
        final String authenticationId = "sonam";
        Jwt jwt = jwt(authenticationId, userId);

        Organization organization1 = new Organization(null, "My good dog food company", userId);
        organizationRepository.save(organization1).subscribe();

        Organization organization2 = new Organization(null, "My shoe company", userId);
        organizationRepository.save(organization2).subscribe();

        Organization organization3 = new Organization(null, "Famous dogs", userId);
        organizationRepository.save(organization3).subscribe();

        assertNotNull(organization1.getId());
        assertNotNull(organization2.getId());
        assertNotNull(organization3.getId());

        List<UUID> ids = List.of(organization1.getId(), organization2.getId(), organization3.getId());

        /*Mono<ArrayList<Organization>> listMono = */
        EntityExchangeResult<List<Organization>> entityExchangeResult = webTestClient.mutateWith(mockJwt().jwt(jwt))
                .put().uri("/organizations/ids")
                .bodyValue(ids)
                .headers(addJwt(jwt)).accept(MediaType.APPLICATION_JSON)
                .exchange().expectBody(new ParameterizedTypeReference<List<Organization>>(){}).returnResult();
        LOG.info("entityExchangeResult: {}",entityExchangeResult.getResponseBody());

        List<Organization> organizationList = entityExchangeResult.getResponseBody();

        LOG.info("assert the list contains the 3 organizations {}", organizationList);
        assertThat(organizationList.contains(organization1)).isTrue();
        assertThat(organizationList.contains(organization2)).isTrue();
        assertThat(organizationList.contains(organization3)).isTrue();
        assertThat(organizationList.contains(new Organization())).isFalse();
    }

    public UUID createOrganizationPosition(Jwt jwt, UUID orgId, String positionName) {
        LOG.info("saving a organization position");

        EntityExchangeResult<Map> entityExchangeResult = webTestClient.mutateWith(mockJwt().jwt(jwt)).post()
                .uri("/organizations/"+orgId+"/positions")
                .headers(addJwt(jwt)).bodyValue(
                        Map.of("organizationId", orgId, "name", positionName)).exchange().expectStatus().isCreated()
                .expectBody(Map.class).returnResult();

        assertThat(entityExchangeResult.getResponseBody().get("id")).isNotNull();
        return UUID.fromString(entityExchangeResult.getResponseBody().get("id").toString());
    }


    private void deleteMyOrganizationCall(Jwt jwt, UUID userId, UUID orgId) {
        LOG.info("add user to organization");

        when(memberClientRoleCleanup.isOrganizationAdmin(orgId, userId)).thenReturn(Mono.just(false));

        organizationUserRepository.countByOrganizationId(orgId).subscribe(aLong -> {
            LOG.info("found {} organizationUsers by orgId: {}", aLong, orgId);
                });

        webTestClient.mutateWith(mockJwt().jwt(jwt)).delete()
                .uri("/organizations/" + orgId + "/users/" + userId + "/data")
                .headers(addJwt(jwt))
                .exchange().expectStatus().isOk().expectBody(Map.class).isEqualTo(Map.of("message", "organization user association deleted only"));


        StepVerifier.create(organizationRepository.findByCreatorUserId(userId)).expectComplete();

        StepVerifier.create(organizationRepository.findById(orgId)).assertNext(org -> {
            assertThat(org.getId()).isEqualTo(orgId);
        }).verifyComplete();

        StepVerifier.create(organizationUserRepository.countByOrganizationId(orgId)).assertNext(aLong -> {
            LOG.info("there should be 0 organizationUser: {}", aLong);
            assertThat(aLong).isEqualTo(3);
        }).verifyComplete();
    }


    private Jwt jwt(String subjectName) {
        return new Jwt("token", null, null,
                Map.of("alg", "none"), Map.of("sub", subjectName, "iss", "https://business1.openissuer.com"));
    }

    private Consumer<HttpHeaders> addJwt(Jwt jwt) {
        return headers -> headers.setBearerAuth(jwt.getTokenValue());
    }
    private Jwt jwt(String subjectName, UUID userId) {
        return new Jwt("token", null, null,
                Map.of("alg", "none"), Map.of("sub", subjectName, "userId", userId.toString(),
                "iss", "https://business1.openissuer.com"));
    }

}
@JsonIgnoreProperties(ignoreUnknown = true, value = {"pageable"})
record RestPage<T>(List<T> content, int number, int size, long totalElements, int numberOfElements, int totalPages)  {
    @JsonCreator(mode = JsonCreator.Mode.PROPERTIES)
    public RestPage(@JsonProperty("content") List<T> content,
                    @JsonProperty("number") int number,
                    @JsonProperty("size") int size,
                    @JsonProperty("totalElements") long totalElements,
                    @JsonProperty("numberOfElements") int numberOfElements

    ) {
        this(content, number, size, totalElements, numberOfElements, calculateTotalPages(totalElements, size));
    }
    public boolean isEmpty() {
        return content.isEmpty();
    }
    public static int calculateTotalPages(long totalElements, int pageSize) {
        if (pageSize == 0) {
            return 0; // Avoid division by zero
        }
        // Use integer arithmetic to ensure correct ceiling calculation
        return (int) Math.ceil((double) totalElements / pageSize);
    }

}
