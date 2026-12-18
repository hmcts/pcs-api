package uk.gov.hmcts.reform.pcs.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.exception.SecurityContextException;
import uk.gov.hmcts.reform.pcs.idam.User;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecurityContextServiceTest {

    @Mock
    private SecurityContext securityContext;
    @Mock
    private Authentication authentication;
    @Mock
    private User user;

    private MockedStatic<SecurityContextHolder> securityContextHolder;

    private static final String SYSTEM_USER_ID = "78acf0a0-079b-3112-8cad-549c81b83510";
    private static final String IDAM_SYSTEM_USERNAME = "pcs-system-user@localhost";

    private SecurityContextService underTest;

    @BeforeEach
    void setUp() {
        securityContextHolder = mockStatic(SecurityContextHolder.class);
        securityContextHolder.when(SecurityContextHolder::getContext).thenReturn(securityContext);

        underTest = new SecurityContextService(SYSTEM_USER_ID, IDAM_SYSTEM_USERNAME);
    }

    @AfterEach
    void tearDown() {
        securityContextHolder.close();
    }

    @Test
    @DisplayName("Should report the system user when the principal carries the configured system uid")
    void isSystemUserForConfiguredUid() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        when(userDetails.getUid()).thenReturn(SYSTEM_USER_ID);

        assertThat(underTest.isSystemUser()).isTrue();
    }

    @Test
    @DisplayName("Should not report the system user for a real user's uid")
    void isSystemUserForOtherUid() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        when(userDetails.getUid()).thenReturn(UUID.randomUUID().toString());

        assertThat(underTest.isSystemUser()).isFalse();
    }

    @Test
    @DisplayName("Should report the IDAM system account whatever the case of its email")
    void isIdamSystemUserForConfiguredUsername() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        when(userDetails.getSub()).thenReturn(IDAM_SYSTEM_USERNAME.toUpperCase());

        assertThat(underTest.isIdamSystemUser()).isTrue();
    }

    @Test
    @DisplayName("Should not report the IDAM system account for another user")
    void isIdamSystemUserForOtherUsername() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        when(userDetails.getSub()).thenReturn("someone@example.com");

        assertThat(underTest.isIdamSystemUser()).isFalse();
    }

    @Test
    @DisplayName("Should not report the system user when there is no authentication")
    void isSystemUserWithNoAuthentication() {
        when(securityContext.getAuthentication()).thenReturn(null);

        assertThat(underTest.isSystemUser()).isFalse();
    }

    @Test
    @DisplayName("Should get the user details from the security context")
    void getUserDetails() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo expectedUserDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(expectedUserDetails);

        UserInfo actualUserDetails = underTest.getCurrentUserDetails();

        assertThat(actualUserDetails).isEqualTo(expectedUserDetails);
    }

    @Test
    @DisplayName("Should get the user auth token from the security context")
    void getCurrentUserAuthToken() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        String expectedAuthHeader = "Bearer user-token";
        when(user.getAuthToken()).thenReturn(expectedAuthHeader);

        String actualAuthToken = underTest.getCurrentUserAuthToken();

        assertThat(actualAuthToken).isEqualTo(expectedAuthHeader);
    }

    @Test
    @DisplayName("Should return null user details when no authentication in the security context")
    void getUserDetailsWhenNoAuthentication() {
        when(securityContext.getAuthentication()).thenReturn(null);

        Exception exception = catchException(() -> underTest.getCurrentUserDetails());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("No authentication instance found");
    }

    @Test
    @DisplayName("Should return null user details when no principal in the security context")
    void getUserDetailsWhenNoPrincipal() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(null);

        Exception exception = catchException(() -> underTest.getCurrentUserDetails());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("Authentication principal is null or not of the expected type");
    }

    @Test
    @DisplayName("Should return null user details for principal of wrong type in the security context")
    void getUserDetailsWhenPrincipalNotAUserType() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(new Object());

        Exception exception = catchException(() -> underTest.getCurrentUserDetails());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("Authentication principal is null or not of the expected type");
    }

    @Test
    @DisplayName("Should get the user ID from the security context")
    void getUserId() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        String expectedUserId = UUID.randomUUID().toString();
        when(userDetails.getUid()).thenReturn(expectedUserId);

        String actualUserId = underTest.getCurrentUserId();

        assertThat(actualUserId).isEqualTo(expectedUserId);
    }

    @Test
    @DisplayName("Should get the user ID from an upper-case UUID uid")
    void getUserIdWhenUidIsUpperCaseUuid() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        String expectedUserId = UUID.randomUUID().toString();
        when(userDetails.getUid()).thenReturn(expectedUserId.toUpperCase());

        String actualUserId = underTest.getCurrentUserId();

        assertThat(actualUserId).isEqualTo(expectedUserId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"7667", "1245", "not-a-uuid"})
    @DisplayName("Should keep an IDAM uid that is not a UUID")
    void getUserIdWhenUidIsNotUuid(String uid) {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);

        UserInfo userDetails = mock(UserInfo.class);
        when(user.getUserDetails()).thenReturn(userDetails);
        when(userDetails.getUid()).thenReturn(uid);

        String actualUserId = underTest.getCurrentUserId();

        assertThat(actualUserId).isEqualTo(uid);
    }

    @Test
    @DisplayName("Should return null user ID when no authentication in the security context")
    void getUserIdWhenNoAuthentication() {
        when(securityContext.getAuthentication()).thenReturn(null);

        Exception exception = catchException(() -> underTest.getCurrentUserId());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("No authentication instance found");
    }

    @Test
    @DisplayName("Should return null user ID when no principal in the security context")
    void getUserIdWhenNoPrincipal() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(null);

        Exception exception = catchException(() -> underTest.getCurrentUserId());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("Authentication principal is null or not of the expected type");
    }

    @Test
    @DisplayName("Should return null user ID for principal of wrong type in the security context")
    void getUserIdWhenPrincipalNotAUserType() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(new Object());

        Exception exception = catchException(() -> underTest.getCurrentUserId());

        assertThat(exception)
            .isInstanceOf(SecurityContextException.class)
            .hasMessage("Authentication principal is null or not of the expected type");
    }

    @Test
    @DisplayName("Should report a citizen from the user's roles")
    void isCitizenWhenRolesIncludeCitizen() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);
        when(user.getUserDetails()).thenReturn(UserInfo.builder().roles(List.of("citizen")).build());

        assertThat(underTest.isCitizen()).isTrue();
    }

    @Test
    @DisplayName("Should not report a citizen for other roles, or for no roles or details")
    void isNotCitizenWithoutTheRole() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);
        when(user.getUserDetails())
            .thenReturn(UserInfo.builder().roles(List.of("caseworker-pcs")).build())
            .thenReturn(UserInfo.builder().build())
            .thenReturn(null);

        assertThat(underTest.isCitizen()).isFalse();
        assertThat(underTest.isCitizen()).isFalse();
        assertThat(underTest.isCitizen()).isFalse();
    }

    @Test
    @DisplayName("Should report a legal representative only from the solicitor role")
    void isLegalRepresentativeOnlyWithTheSolicitorRole() {
        when(securityContext.getAuthentication()).thenReturn(authentication);
        when(authentication.getPrincipal()).thenReturn(user);
        when(user.getUserDetails())
            .thenReturn(UserInfo.builder().roles(List.of("caseworker-pcs-solicitor")).build())
            .thenReturn(UserInfo.builder().roles(List.of("caseworker-pcs", "judge")).build())
            .thenReturn(UserInfo.builder().build())
            .thenReturn(null);

        assertThat(underTest.isLegalRepresentative()).isTrue();
        assertThat(underTest.isLegalRepresentative()).isFalse();
        assertThat(underTest.isLegalRepresentative()).isFalse();
        assertThat(underTest.isLegalRepresentative()).isFalse();
    }

}
