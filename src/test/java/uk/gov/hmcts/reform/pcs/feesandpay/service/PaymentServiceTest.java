package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.instancio.Instancio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.SystemEventAction;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutionContext;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.reform.payments.client.PaymentsClient;
import uk.gov.hmcts.reform.payments.client.models.CasePaymentRequestDto;
import uk.gov.hmcts.reform.payments.client.models.FeeDto;
import uk.gov.hmcts.reform.payments.client.models.PaymentDto;
import uk.gov.hmcts.reform.payments.request.CardPaymentServiceRequestDTO;
import uk.gov.hmcts.reform.payments.request.CreateServiceRequestDTO;
import uk.gov.hmcts.reform.payments.request.PBAServiceRequestDTO;
import uk.gov.hmcts.reform.payments.response.CardPaymentServiceRequestResponse;
import uk.gov.hmcts.reform.payments.response.PBAServiceRequestResponse;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentSupersededReferenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CounterClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentSupersededReferenceRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppFeeCalculator;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimFeeCalculator;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.mapper.PaymentRequestMapper;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CardPaymentStatusResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentRequest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.model.Payment;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatusCallback;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaAccountsResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaPaymentRequest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaPaymentResponse;
import uk.gov.hmcts.reform.pcs.idam.IdamAuthenticator;
import uk.gov.hmcts.reform.pcs.idam.User;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final long CASE_REFERENCE = 123L;
    private static final String CCD_CASE_NUMBER = "1111-2222-3333-4444";
    private static final int VOLUME = 2;
    private static final String RESPONSIBLE_PARTY = "Applicant";
    private static final UUID RESPONSIBLE_PARTY_ID = UUID.randomUUID();
    private static final String SYSTEM_USER_BEARER = "Bearer sys-token";
    private static final BigDecimal CALCULATED_AMOUNT = new BigDecimal("808.00");
    private static final String SERVICE_REQUEST_REFERENCE = "SR-123";
    private static final String CALLBACK_URL = "https://etc:123/service-request-update";
    private static final String HMCTS_ORG_ID = "TEST_ORG";
    private static final int FEE_PAYMENT_ID = 42;

    @Mock
    private PaymentsClient paymentsClient;
    @Mock
    private PaymentRequestMapper paymentRequestMapper;
    @Mock
    private IdamTokenProvider systemUpdateUserTokenProvider;
    @Mock
    private FeePaymentRepository feePaymentRepository;
    @Mock
    private FeePaymentSupersededReferenceRepository supersededReferenceRepository;
    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PaymentCallbackStrategyFactory paymentCallbackStrategyFactory;
    @Mock
    private IdamAuthenticator idamAuthenticator;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private SystemEventExecutor systemEventExecutor;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private EntityManager entityManager;
    @Mock
    private FeeService feeService;
    @Mock
    private CounterClaimFeeCalculator counterClaimFeeCalculator;
    @Mock
    private GenAppFeeCalculator genAppFeeCalculator;
    @Mock
    private CounterClaimRepository counterClaimRepository;
    @Mock
    private GenAppRepository genAppRepository;
    @Mock
    private PartyService partyService;
    @Mock
    private ObjectProvider<PaymentService> self;
    @Mock
    private PaymentService proxiedPaymentService;
    @Mock
    private User user;
    @Mock
    private UserInfo userDetails;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Captor
    private ArgumentCaptor<CreateServiceRequestDTO> createServiceRequestCaptor;
    @Captor
    private ArgumentCaptor<CardPaymentServiceRequestDTO> cardPaymentRequestCaptor;
    @Captor
    private ArgumentCaptor<PBAServiceRequestDTO> pbaPaymentRequestCaptor;

    @InjectMocks
    private PaymentService underTest;

    @BeforeEach
    void setUp() {
        lenient().when(systemUpdateUserTokenProvider.getAuthToken()).thenReturn(SYSTEM_USER_BEARER);
        lenient().when(feePaymentRepository.findCaseReference(anyString())).thenReturn(Optional.of(1234L));
        lenient().when(systemEventExecutor.execute(anyLong(), any(UUID.class), any(SystemEventAction.class)))
            .thenAnswer(invocation -> {
                invocation.getArgument(2, SystemEventAction.class).execute(
                    new SystemEventExecutionContext(1234L, UUID.randomUUID(), "PCS", "PENDING_CASE_ISSUED"));
                return null;
            });
        lenient().doAnswer(invocation -> {
            invocation.<Consumer<Object>>getArgument(0).accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());

        setPrivateField(underTest, "callbackUrl", CALLBACK_URL);
        setPrivateField(underTest, "hmctsOrgId", HMCTS_ORG_ID);
        setPrivateField(underTest, "objectMapper", objectMapper);
    }

    @Nested
    @DisplayName("Create service request from Task Data")
    class CreateServiceRequestFromTaskDataTests {

        @Test
        void shouldCreateServiceRequestSuccessfully() {
            // Given
            FeeDetails feeDetails = Instancio.create(FeeDetails.class);
            paymentsClientDependencies(feeDetails);
            stubPcsCaseEntity();
            PaymentServiceResponse expectedResponse = createPaymentServiceResponse();
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenReturn(expectedResponse);
            FeesAndPayTaskData feesAndPayTaskData = createFeesAndPayTaskData(feeDetails);

            // When
            PaymentServiceResponse result = underTest.createServiceRequest(feesAndPayTaskData);

            // Then
            assertServiceRequestCreation(feesAndPayTaskData, result);
        }

        @Test
        void shouldCreateServiceRequest_NoPCSCase() {
            // Given
            FeeDetails feeDetails = Instancio.create(FeeDetails.class);
            when(pcsCaseService.retrieveClaimEntity(anyLong())).thenThrow(new CaseNotFoundException(222L));

            // When
            assertThatThrownBy(() -> underTest.createServiceRequest(createFeesAndPayTaskData(feeDetails)))
                .isInstanceOf(CaseNotFoundException.class);
        }

        @Test
        void shouldPersistFeePaymentWhenCreatingServiceRequest() {
            // Given
            FeeDetails feeDetails = createFeeDetails();
            paymentsClientDependencies(feeDetails);
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenReturn(createPaymentServiceResponse());
            FeesAndPayTaskData feesAndPayTaskData = createFeesAndPayTaskData(feeDetails);
            PcsCaseEntity pcsCaseEntity = setupPcsCase(claimPartyEntity());

            // When
            underTest.createServiceRequest(feesAndPayTaskData);

            // Then
            ArgumentCaptor<FeePaymentEntity> captor = ArgumentCaptor.forClass(FeePaymentEntity.class);
            verify(feePaymentRepository).save(captor.capture());
            FeePaymentEntity saved = captor.getValue();

            assertThat(saved.getClaim()).isSameAs(pcsCaseEntity.getClaims().getFirst());
            assertThat(saved.getServiceRequestReference()).isEqualTo(SERVICE_REQUEST_REFERENCE);
            assertThat(saved.getAmount()).isEqualByComparingTo(CALCULATED_AMOUNT);
            assertThat(saved.getClaim().getLastModified()).isNull();
        }

        @Test
        void shouldThrowPaymentExceptionWhenFeesAndPayTaskDataCannotBeSerialisedToJson() throws Exception {
            // Given
            FeeDetails feeDetails = createFeeDetails();
            ObjectMapper mapper = mock(ObjectMapper.class);
            when(mapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("Unable to write to json") {});
            setPrivateField(underTest, "objectMapper", mapper);
            FeesAndPayTaskData feesAndPayTaskData = createFeesAndPayTaskData(feeDetails);

            // When / Then
            assertThatExceptionOfType(PaymentException.class)
                .isThrownBy(() -> underTest.createServiceRequest(feesAndPayTaskData))
                .withMessageContaining("Unable to write to json");
            verifyNoInteractions(paymentsClient);
        }
    }

    @Nested
    @DisplayName("Process payment request tests")
    class ProcessPaymentRequestTests {

        @ParameterizedTest
        @EnumSource(PaymentStatus.class)
        void shouldProcessPaymentResponse(PaymentStatus status) {
            // Given
            String requestReference = UUID.randomUUID().toString();
            String paymentReference = UUID.randomUUID().toString();
            Payment payment = Payment.builder().paymentReference(paymentReference).build();
            PaymentStatusCallback paymentStatusCallback = PaymentStatusCallback.builder()
                .serviceRequestReference(requestReference).serviceRequestStatus(status.getValue())
                .payment(payment).build();

            ClaimEntity claimEntity = new ClaimEntity();
            FeePaymentEntity feePaymentEntity = FeePaymentEntity.builder()
                .claim(claimEntity)
                .serviceRequestReference(requestReference)
                .paymentCallbackHandlerType(CLAIM)
                .build();

            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(requestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(paymentCallbackStrategyFactory.getStrategy(any(PaymentCallbackHandlerType.class)))
                .thenReturn(mock(MakeAClaimPaymentCallbackHandler.class));

            // When
            underTest.processPaymentResponse(paymentStatusCallback);

            // Then
            verify(feePaymentRepository).findByServiceRequestReferenceForUpdate(requestReference);
            ArgumentCaptor<FeePaymentEntity> feePaymentCaptor = ArgumentCaptor.forClass(FeePaymentEntity.class);
            verify(feePaymentRepository).save(feePaymentCaptor.capture());
            FeePaymentEntity paymentEntity = feePaymentCaptor.getValue();

            assertThat(paymentEntity.getServiceRequestReference()).isEqualTo(requestReference);
            assertThat(paymentEntity.getPaymentStatus()).isEqualTo(status);
            assertThat(paymentEntity.getExternalReference()).isEqualTo(paymentReference);
            assertThat(paymentEntity.getPaidServiceRequestReference())
                .isEqualTo(status == PaymentStatus.PAID ? requestReference : null);
            assertThat(claimEntity.getLastModified()).isNull();
        }

        @Test
        void shouldNotUpdateFeePaymentWhenRequestReferenceNotFound() {
            // Given
            String requestReference = UUID.randomUUID().toString();
            PaymentStatusCallback paymentStatusCallback = PaymentStatusCallback.builder()
                .serviceRequestReference(requestReference)
                .serviceRequestStatus(PaymentStatus.PAID.getValue())
                .payment(Payment.builder().paymentReference(UUID.randomUUID().toString()).build())
                .build();
            when(feePaymentRepository.findCaseReference(requestReference)).thenReturn(Optional.empty());

            // When
            underTest.processPaymentResponse(paymentStatusCallback);

            // Then
            verify(systemEventExecutor, never()).execute(anyLong(), any(UUID.class), any(SystemEventAction.class));
            verify(feePaymentRepository, never()).save(any(FeePaymentEntity.class));
        }

        @Test
        void shouldCallPaymentCallbackStrategyWhenStrategyExistsForJourneyId() {
            // Given
            String requestReference = UUID.randomUUID().toString();
            String paymentReference = UUID.randomUUID().toString();
            Payment payment = Payment.builder().paymentReference(paymentReference).build();
            PaymentStatusCallback paymentStatusCallback = PaymentStatusCallback.builder()
                .serviceRequestReference(requestReference).serviceRequestStatus(PaymentStatus.PAID.getValue())
                .payment(payment).build();
            FeePaymentEntity feePaymentEntity = FeePaymentEntity.builder()
                .claim(new ClaimEntity())
                .paymentStatus(PaymentStatus.NOT_PAID)
                .serviceRequestReference(requestReference)
                .paymentCallbackHandlerType(CLAIM)
                .build();
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(requestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            PaymentCallbackStrategy strategy = mock(PaymentCallbackStrategy.class);
            when(paymentCallbackStrategyFactory.getStrategy(CLAIM)).thenReturn(strategy);

            // When
            underTest.processPaymentResponse(paymentStatusCallback);

            // Then
            verify(strategy).handle(paymentStatusCallback, feePaymentEntity, "PENDING_CASE_ISSUED");
            verify(feePaymentRepository).save(feePaymentEntity);
        }

        @Test
        void shouldSkipStrategyAndStillSaveWhenNoStrategyRegisteredForJourneyId() {
            // Given
            String requestReference = UUID.randomUUID().toString();
            Payment payment = Payment.builder().paymentReference(UUID.randomUUID().toString()).build();
            PaymentStatusCallback paymentStatusCallback = PaymentStatusCallback.builder()
                .serviceRequestReference(requestReference).serviceRequestStatus(PaymentStatus.PAID.getValue())
                .payment(payment).build();
            FeePaymentEntity feePaymentEntity = FeePaymentEntity.builder()
                .claim(new ClaimEntity())
                .paymentStatus(PaymentStatus.NOT_PAID)
                .serviceRequestReference(requestReference)
                .paymentCallbackHandlerType(CLAIM)
                .build();
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(requestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(paymentCallbackStrategyFactory.getStrategy(CLAIM)).thenReturn(null);

            // When
            underTest.processPaymentResponse(paymentStatusCallback);

            // Then
            verify(feePaymentRepository).save(feePaymentEntity);
        }
    }

    @Nested
    @DisplayName("Save new fee payment")
    class SaveNewFeePaymentTests {

        @Test
        void shouldSaveNewFeePaymentWithExpectedFields() throws IOException {
            // Given
            FeeDetails feeDetails = createFeeDetails();
            FeesAndPayTaskData feesAndPayTaskData = createFeesAndPayTaskData(feeDetails);
            String asString = objectMapper.writeValueAsString(feesAndPayTaskData);
            ClaimEntity claimEntity = new ClaimEntity();

            // When
            underTest.saveNewFeePayment(asString, feesAndPayTaskData, claimEntity, SERVICE_REQUEST_REFERENCE);

            // Then
            ArgumentCaptor<FeePaymentEntity> captor = ArgumentCaptor.forClass(FeePaymentEntity.class);
            verify(feePaymentRepository).save(captor.capture());
            FeePaymentEntity saved = captor.getValue();

            assertThat(saved.getClaim()).isSameAs(claimEntity);
            assertThat(claimEntity.getLastModified()).isNull();
            assertThat(saved.getServiceRequestReference()).isEqualTo(SERVICE_REQUEST_REFERENCE);
            assertThat(saved.getAmount()).isEqualByComparingTo(CALCULATED_AMOUNT);
        }

        @Test
        void shouldSaveTaskDataAndJourneyIdWhenSavingNewFeePayment() throws Exception {
            // Given
            FeeDetails feeDetails = createFeeDetails();
            FeesAndPayTaskData feesAndPayTaskData = createFeesAndPayTaskData(feeDetails);
            String taskDataJson = objectMapper.writeValueAsString(feesAndPayTaskData);
            ClaimEntity claimEntity = new ClaimEntity();

            // When
            underTest.saveNewFeePayment(taskDataJson, feesAndPayTaskData, claimEntity, SERVICE_REQUEST_REFERENCE);

            // Then
            ArgumentCaptor<FeePaymentEntity> captor = ArgumentCaptor.forClass(FeePaymentEntity.class);
            verify(feePaymentRepository).save(captor.capture());
            FeePaymentEntity saved = captor.getValue();

            assertThat(saved.getTaskData()).isEqualTo(taskDataJson);
            assertThat(saved.getPaymentCallbackHandlerType()).isEqualTo(CLAIM);
        }

    }

    @Nested
    @DisplayName("Create payment request")
    class CreatePaymentRequest {

        @Test
        void shouldCreatePaymentRequest() {
            // Given
            final String serviceRequestReference = "SR-1234";

            final BigDecimal expectedAmount = new BigDecimal("10.99");
            final String expectedLanguage = "en";
            final String expectedReturnUrl = "some return URL";

            final String expectedPaymentReference = "some payment reference";
            final String expectedPaymentStatus = "some payment status";
            final String expectedNextUrl = "some next url";

            CreateCardPaymentRequest cardPaymentRequest = CreateCardPaymentRequest.builder()
                .amount(expectedAmount)
                .language(expectedLanguage)
                .returnUrl(expectedReturnUrl)
                .build();

            CardPaymentServiceRequestResponse paymentServiceResponse = CardPaymentServiceRequestResponse.builder()
                .paymentReference(expectedPaymentReference)
                .status(expectedPaymentStatus)
                .nextUrl(expectedNextUrl)
                .build();

            when(paymentsClient.createGovPayCardPaymentRequest(anyString(),
                                                               anyString(),
                                                               any(CardPaymentServiceRequestDTO.class)))
                .thenReturn(paymentServiceResponse);

            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));

            // When
            CreateCardPaymentResponse cardPaymentResponse = underTest.createPaymentRequest(
                serviceRequestReference,
                cardPaymentRequest
            );

            // Then
            verify(paymentsClient).createGovPayCardPaymentRequest(eq(serviceRequestReference),
                                                                  eq(SYSTEM_USER_BEARER),
                                                                  cardPaymentRequestCaptor.capture());

            CardPaymentServiceRequestDTO cardPaymentRequestDto = cardPaymentRequestCaptor.getValue();

            assertThat(cardPaymentRequestDto.getAmount()).isEqualTo(expectedAmount);
            assertThat(cardPaymentRequestDto.getLanguage()).isEqualTo(expectedLanguage);
            assertThat(cardPaymentRequestDto.getReturnUrl()).isEqualTo(expectedReturnUrl);

            assertThat(cardPaymentResponse.getPaymentReference()).isEqualTo(expectedPaymentReference);
            assertThat(cardPaymentResponse.getStatus()).isEqualTo(expectedPaymentStatus);
            assertThat(cardPaymentResponse.getNextUrl()).isEqualTo(expectedNextUrl);
            verify(feePaymentRepository, never()).save(any());
        }

        @ParameterizedTest
        @CsvSource(nullValues = "null", value = {
            "cy, cy", "CY, cy", "Welsh, cy", "welsh, cy",
            "en, en", "English, en", "some language, en", "null, en"
        })
        void shouldSendGovPayLanguageCode(String requestLanguage, String expectedLanguage) {
            // Given
            final String serviceRequestReference = "SR-1234";

            CreateCardPaymentRequest cardPaymentRequest = CreateCardPaymentRequest.builder()
                .amount(new BigDecimal("10.99"))
                .language(requestLanguage)
                .returnUrl("some return URL")
                .build();

            when(paymentsClient.createGovPayCardPaymentRequest(anyString(),
                                                               anyString(),
                                                               any(CardPaymentServiceRequestDTO.class)))
                .thenReturn(CardPaymentServiceRequestResponse.builder().build());

            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));

            // When
            underTest.createPaymentRequest(serviceRequestReference, cardPaymentRequest);

            // Then
            verify(paymentsClient).createGovPayCardPaymentRequest(eq(serviceRequestReference),
                                                                  eq(SYSTEM_USER_BEARER),
                                                                  cardPaymentRequestCaptor.capture());
            assertThat(cardPaymentRequestCaptor.getValue().getLanguage()).isEqualTo(expectedLanguage);
        }

        @Test
        void shouldThrowExceptionCreatingPaymentRequestForUnknownServiceRequest() {
            // Given
            String serviceRequestReference = "SR-1234";
            CreateCardPaymentRequest cardPaymentRequest = mock(CreateCardPaymentRequest.class);

            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.empty());

            // When
            Throwable throwable = catchThrowable(() -> underTest.createPaymentRequest(
                serviceRequestReference,
                cardPaymentRequest
            ));

            // Then
            assertThat(throwable).isInstanceOf(FeePaymentNotFoundException.class);
        }

        @Test
        void shouldCreatePaymentRequestWhenPreviousPaymentWasNotPaid() {
            // Given
            String serviceRequestReference = "SR-1234";
            final BigDecimal expectedAmount = new BigDecimal("10.99");
            final String expectedLanguage = "some language";
            final String expectedReturnUrl = "some return URL";
            final String expectedPaymentReference = "some payment reference";
            final String expectedPaymentStatus = "some payment status";
            final String expectedNextUrl = "some next url";

            CreateCardPaymentRequest cardPaymentRequest = CreateCardPaymentRequest.builder()
                .amount(expectedAmount)
                .language(expectedLanguage)
                .returnUrl(expectedReturnUrl)
                .build();

            CardPaymentServiceRequestResponse paymentServiceResponse = CardPaymentServiceRequestResponse.builder()
                .paymentReference(expectedPaymentReference)
                .status(expectedPaymentStatus)
                .nextUrl(expectedNextUrl)
                .build();

            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentEntity.getPaymentStatus()).thenReturn(PaymentStatus.NOT_PAID);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(paymentsClient.createGovPayCardPaymentRequest(anyString(),
                                                               anyString(),
                                                               any(CardPaymentServiceRequestDTO.class)))
                .thenReturn(paymentServiceResponse);

            // When
            CreateCardPaymentResponse cardPaymentResponse = underTest.createPaymentRequest(
                serviceRequestReference,
                cardPaymentRequest
            );

            // Then
            verify(paymentsClient).createGovPayCardPaymentRequest(eq(serviceRequestReference),
                                                                  eq(SYSTEM_USER_BEARER),
                                                                  any(CardPaymentServiceRequestDTO.class));
            assertThat(cardPaymentResponse.getPaymentReference()).isEqualTo(expectedPaymentReference);
            assertThat(cardPaymentResponse.getNextUrl()).isEqualTo(expectedNextUrl);
        }

        @ParameterizedTest
        @EnumSource(value = PaymentStatus.class, names = {"PAID", "PARTIALLY_PAID"})
        void shouldThrowExceptionIfServiceRequestAlreadyHasAPaymentStatus(PaymentStatus paymentStatus) {
            // Given
            String serviceRequestReference = "SR-1234";
            CreateCardPaymentRequest cardPaymentRequest = mock(CreateCardPaymentRequest.class);

            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(feePaymentEntity.getPaymentStatus()).thenReturn(paymentStatus);

            // When
            Throwable throwable = catchThrowable(() -> underTest.createPaymentRequest(
                serviceRequestReference,
                cardPaymentRequest
            ));

            // Then
            assertThat(throwable).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("Get payment status")
    class GetPaymentStatus {

        @Test
        void shouldGetPaymentStatus() {
            // Given
            String paymentReference = "CP-123";
            String expectedStatus = "some status";

            PaymentDto paymentDto = PaymentDto.builder()
                .status(expectedStatus)
                .build();

            when(paymentsClient.getGovPayCardPaymentStatusWithCallback(paymentReference, SYSTEM_USER_BEARER))
                .thenReturn(paymentDto);

            // When
            CardPaymentStatusResponse paymentStatusResponse = underTest.getPaymentStatus(paymentReference);

            // Then
            assertThat(paymentStatusResponse.getStatus()).isEqualTo(expectedStatus);
        }

    }

    @Nested
    @DisplayName("Get PBA accounts")
    class GetPbaAccounts {

        @Test
        void shouldGetPbaAccounts() {
            // Given
            String authToken = UUID.randomUUID().toString();
            String uid = UUID.randomUUID().toString();
            List<String> pbaAccounts = List.of("pba123");

            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            when(user.getUserDetails()).thenReturn(userDetails);
            when(userDetails.getUid()).thenReturn(uid);
            when(organisationService.getOrganisationPaymentAccount(uid)).thenReturn(pbaAccounts);

            // When
            PbaAccountsResponse response = underTest.getPbaAccounts(authToken);

            // Then
            assertThat(response.getPbaAccounts()).isEqualTo(pbaAccounts);
        }

        @Test
        void shouldGetPbaAccounts_WithNullPbaAccounts() {
            // Given
            String authToken = UUID.randomUUID().toString();
            String uid = UUID.randomUUID().toString();

            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            when(user.getUserDetails()).thenReturn(userDetails);
            when(userDetails.getUid()).thenReturn(uid);

            // When
            PbaAccountsResponse response = underTest.getPbaAccounts(authToken);

            // Then
            assertThat(response.getPbaAccounts()).isEqualTo(List.of());
        }

    }

    @Nested
    @DisplayName("create PBA payment")
    class CreatePbaPaymentRequest {

        @Test
        void createPbaPaymentRequest_WithUnpaidFee_ReturnsPBAServiceRequestResponse() {
            // Given
            String authToken = UUID.randomUUID().toString();
            String uid = UUID.randomUUID().toString();
            String serviceRequestReference = "abc";

            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            when(user.getUserDetails()).thenReturn(userDetails);
            when(userDetails.getUid()).thenReturn(uid);
            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(feePaymentEntity.getPaymentStatus()).thenReturn(PaymentStatus.NOT_PAID);
            PbaPaymentRequest pbaPaymentRequest = PbaPaymentRequest.builder()
                .amount(new BigDecimal("1"))
                .pbaAccount("pba123")
                .customerReference("customerRef")
                .build();

            String paymentReference = "pay";
            String status = "Success";
            String dateCreated = "Date";

            PBAServiceRequestResponse pbaServiceRequestResponse = PBAServiceRequestResponse.builder()
                .paymentReference(paymentReference)
                .status(status)
                .dateCreated(dateCreated)
                .build();

            when(paymentsClient.createPbaPayment(any(), anyString(), any())).thenReturn(pbaServiceRequestResponse);

            // When
            PbaPaymentResponse response = underTest.createPbaPaymentRequest(
                authToken,
                serviceRequestReference,
                pbaPaymentRequest
            );

            // Then
            verify(organisationService).getOrganisationName(uid);
            verify(paymentsClient).createPbaPayment(eq(serviceRequestReference),
                                                                  eq(SYSTEM_USER_BEARER),
                                                                  pbaPaymentRequestCaptor.capture());
            PBAServiceRequestDTO capturedPaymentRequest = pbaPaymentRequestCaptor.getValue();
            assertThat(capturedPaymentRequest.getAccountNumber()).isEqualTo(pbaPaymentRequest.getPbaAccount());
            assertThat(capturedPaymentRequest.getAmount()).isEqualTo(pbaPaymentRequest.getAmount());
            assertThat(capturedPaymentRequest.getCustomerReference())
                .isEqualTo(pbaPaymentRequest.getCustomerReference());
            assertThat(capturedPaymentRequest.getIdempotencyKey()).isEqualTo(serviceRequestReference);
            assertThat(response.getPaymentReference()).isEqualTo(paymentReference);
            assertThat(response.getStatus()).isEqualTo(status);
            assertThat(response.getDateCreated()).isEqualTo(dateCreated);
        }

        @ParameterizedTest
        @EnumSource(value = PaymentStatus.class, names = {"PAID", "PARTIALLY_PAID"})
        void shouldThrowExceptionIfServiceRequestAlreadyHasAPaymentStatus(PaymentStatus paymentStatus) {
            // Given
            String authToken = UUID.randomUUID().toString();
            String serviceRequestReference = "abc";

            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            FeePaymentEntity feePaymentEntity = mock(FeePaymentEntity.class);
            when(feePaymentRepository.findByServiceRequestReference(serviceRequestReference))
                .thenReturn(Optional.of(feePaymentEntity));
            when(feePaymentEntity.getPaymentStatus()).thenReturn(paymentStatus);
            PbaPaymentRequest pbaPaymentRequest = PbaPaymentRequest.builder()
                .amount(new BigDecimal("1"))
                .pbaAccount("pba123")
                .customerReference("customerRef")
                .build();

            // When
            Throwable throwable = catchThrowable(() -> underTest.createPbaPaymentRequest(
                authToken,
                serviceRequestReference,
                pbaPaymentRequest
            ));

            // Then
            verify(organisationService, never()).getOrganisationName(anyString());
            assertThat(throwable).isInstanceOf(IllegalStateException.class);
            assertThat(throwable).hasMessage(
                "Service request " + serviceRequestReference + " already has a completed status"
            );
        }

        @Test
        void shouldThrowExceptionIfServiceRequestFeeNotFound() {
            // Given
            String authToken = UUID.randomUUID().toString();
            String serviceRequestReference = "abc";

            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            PbaPaymentRequest pbaPaymentRequest = PbaPaymentRequest.builder()
                .amount(new BigDecimal("1"))
                .pbaAccount("pba123")
                .customerReference("customerRef")
                .build();

            // When
            Throwable throwable = catchThrowable(() -> underTest.createPbaPaymentRequest(
                authToken,
                serviceRequestReference,
                pbaPaymentRequest
            ));

            // Then
            verify(paymentsClient, never()).createPbaPayment(any(), anyString(), any());
            verify(organisationService, never()).getOrganisationName(anyString());
            assertThat(throwable).isInstanceOf(FeePaymentNotFoundException.class);
        }

    }

    @Nested
    @DisplayName("Replace an unpaid service request when the fee has changed")
    class ReplaceUnpaidServiceRequestTests {

        @BeforeEach
        void replacementRunsOnThisService() {
            lenient().when(self.getObject()).thenReturn(underTest);
        }

        @Test
        void shouldPointTheExistingRowAtTheNewServiceRequest() throws Exception {
            ObjectMapper mapper = mock(ObjectMapper.class);
            setPrivateField(underTest, "objectMapper", mapper);
            FeeDetails original = FeeDetails.builder()
                .code("FEE1")
                .description("old")
                .feeAmount(new BigDecimal("404.00"))
                .version(1)
                .build();
            FeeDetails updated = FeeDetails.builder()
                .code("FEE1")
                .description("new")
                .feeAmount(new BigDecimal("455.00"))
                .version(2)
                .build();
            FeesAndPayTaskData taskData = createFeesAndPayTaskData(original);
            FeePaymentEntity feePayment = FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .serviceRequestReference("SR-OLD")
                .amount(original.getFeeAmount())
                .taskData("{\"stored\":true}")
                .paymentStatus(PaymentStatus.NOT_PAID)
                .build();
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            paymentsClientDependencies(updated);
            when(mapper.readValue(anyString(), eq(FeesAndPayTaskData.class))).thenReturn(taskData);
            when(mapper.writeValueAsString(any(FeesAndPayTaskData.class))).thenReturn("{\"feeAmount\":\"455.00\"}");
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenReturn(PaymentServiceResponse.builder().serviceRequestReference("SR-NEW").build());

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-NEW");
            assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-NEW");
            assertThat(feePayment.getAmount()).isEqualByComparingTo("455.00");
            assertThat(feePayment.getTaskData()).isEqualTo("{\"feeAmount\":\"455.00\"}");
            assertThat(feePayment.isReplacementPending()).isFalse();
            ArgumentCaptor<FeesAndPayTaskData> savedTaskData = ArgumentCaptor.forClass(FeesAndPayTaskData.class);
            verify(mapper).writeValueAsString(savedTaskData.capture());
            assertThat(savedTaskData.getValue().getFeeDetails().getFeeAmount()).isEqualByComparingTo("455.00");
            ArgumentCaptor<FeePaymentSupersededReferenceEntity> superseded = ArgumentCaptor.forClass(
                FeePaymentSupersededReferenceEntity.class);
            verify(supersededReferenceRepository).save(superseded.capture());
            assertThat(superseded.getValue().getFeePaymentId()).isEqualTo(FEE_PAYMENT_ID);
            assertThat(superseded.getValue().getServiceRequestReference()).isEqualTo("SR-OLD");
            assertThat(superseded.getValue().getFeeAmount()).isEqualByComparingTo("404.00");
            verify(feePaymentRepository, times(2)).save(feePayment);
            verify(entityManager, times(2)).refresh(feePayment);
            verify(pcsCaseService, never()).retrieveClaimEntity(anyLong());
        }

        @Test
        void shouldLeaveAPaidServiceRequestUnchanged() {
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.PAID, "404.00");
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            assertThat(feePayment.getAmount()).isEqualByComparingTo("404.00");
            verifyNoInteractions(paymentsClient);
        }

        @Test
        void shouldKeepTheReferenceWhenTheAmountIsUnchanged() {
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "455.00");
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            verifyNoInteractions(paymentsClient);
            verify(feePaymentRepository, never()).save(any());
        }

        @Test
        void shouldKeepTheReferenceWhenTheNewServiceRequestCannotBeCreated() throws Exception {
            ObjectMapper mapper = mock(ObjectMapper.class);
            setPrivateField(underTest, "objectMapper", mapper);
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "404.00");
            feePayment.setTaskData("{\"stored\":true}");
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();
            paymentsClientDependencies(updated);
            when(mapper.readValue(anyString(), eq(FeesAndPayTaskData.class)))
                .thenReturn(createFeesAndPayTaskData(updated));
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenThrow(new RuntimeException("payments down"));

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
            assertThat(feePayment.isReplacementPending()).isFalse();
            verify(feePaymentRepository, times(2)).save(feePayment);
            verify(supersededReferenceRepository, never()).save(any());
        }

        @Test
        void shouldNotRaiseAnotherRequestWhenAReplacementIsAlreadyPending() {
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "404.00");
            feePayment.setReplacementPending(true);
            feePayment.setReplacementPendingSince(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(10));
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            verifyNoInteractions(paymentsClient);
            verify(feePaymentRepository, never()).save(any());
            verify(supersededReferenceRepository, never()).save(any());
        }

        @Test
        void shouldReplaceAgainWhenThePendingMarkerHasExpired() throws Exception {
            ObjectMapper mapper = mock(ObjectMapper.class);
            setPrivateField(underTest, "objectMapper", mapper);
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "404.00");
            feePayment.setTaskData("{\"stored\":true}");
            feePayment.setReplacementPending(true);
            feePayment.setReplacementPendingSince(LocalDateTime.now(ZoneOffset.UTC).minusHours(2));
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();
            paymentsClientDependencies(updated);
            when(mapper.readValue(anyString(), eq(FeesAndPayTaskData.class)))
                .thenReturn(createFeesAndPayTaskData(updated));
            when(mapper.writeValueAsString(any(FeesAndPayTaskData.class))).thenReturn("{\"feeAmount\":\"455.00\"}");
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenReturn(PaymentServiceResponse.builder().serviceRequestReference("SR-NEW").build());

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-NEW");
            assertThat(feePayment.isReplacementPending()).isFalse();
            assertThat(feePayment.getReplacementPendingSince()).isNull();
            verify(paymentsClient).createServiceRequest(any(), any(CreateServiceRequestDTO.class));
        }

        @Test
        void shouldClearAnExpiredMarkerWhenTheAmountAlreadyMatches() {
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "455.00");
            feePayment.setReplacementPending(true);
            feePayment.setReplacementPendingSince(null);
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            assertThat(feePayment.isReplacementPending()).isFalse();
            assertThat(feePayment.getReplacementPendingSince()).isNull();
            verify(feePaymentRepository).save(feePayment);
            verifyNoInteractions(paymentsClient);
        }

        @Test
        void shouldLeaveTheMarkerWhenTheReplacementCannotBeStored() throws Exception {
            ObjectMapper mapper = mock(ObjectMapper.class);
            setPrivateField(underTest, "objectMapper", mapper);
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "404.00");
            feePayment.setTaskData("{\"stored\":true}");
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();
            paymentsClientDependencies(updated);
            when(mapper.readValue(anyString(), eq(FeesAndPayTaskData.class)))
                .thenReturn(createFeesAndPayTaskData(updated));
            when(mapper.writeValueAsString(any(FeesAndPayTaskData.class))).thenReturn("{\"feeAmount\":\"455.00\"}");
            when(paymentsClient.createServiceRequest(any(), any(CreateServiceRequestDTO.class)))
                .thenReturn(PaymentServiceResponse.builder().serviceRequestReference("SR-NEW").build());
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID))
                .thenReturn(Optional.of(feePayment))
                .thenThrow(new RuntimeException("lock timeout"));

            assertThatThrownBy(() -> underTest.replaceUnpaidServiceRequest(feePayment, updated))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("lock timeout");
            assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
            assertThat(feePayment.isReplacementPending()).isTrue();
            verify(supersededReferenceRepository, never()).save(any());
        }

        @Test
        void shouldKeepTheReferenceWhenTheStoredTaskDataCannotBeRead() {
            FeePaymentEntity feePayment = lockedFeePayment(PaymentStatus.NOT_PAID, "404.00");
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            String reference = underTest.replaceUnpaidServiceRequest(feePayment, updated);

            assertThat(reference).isEqualTo("SR-OLD");
            assertThat(feePayment.getServiceRequestReference()).isEqualTo("SR-OLD");
            verifyNoInteractions(paymentsClient);
            verify(feePaymentRepository, never()).save(any());
        }

        @Test
        void shouldThrowWhenTheFeeRowCannotBeLocked() {
            FeePaymentEntity feePayment = FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .serviceRequestReference("SR-OLD")
                .amount(new BigDecimal("404.00"))
                .build();
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID))
                .thenThrow(new RuntimeException("lock timeout"));
            FeeDetails updated = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();

            assertThatThrownBy(() -> underTest.replaceUnpaidServiceRequest(feePayment, updated))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("lock timeout");
            verifyNoInteractions(paymentsClient);
        }

        private FeePaymentEntity lockedFeePayment(PaymentStatus status, String amount) {
            FeePaymentEntity feePayment = FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .serviceRequestReference("SR-OLD")
                .amount(new BigDecimal(amount))
                .paymentStatus(status)
                .build();
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            return feePayment;
        }
    }

    @Nested
    @DisplayName("A superseded service request reference")
    class SupersededServiceRequestReference {

        private static final String OLD_REFERENCE = "SR-OLD";
        private static final String CURRENT_REFERENCE = "SR-NEW";

        @Test
        void shouldMarkTheRowPaidAndIssueTheClaimOnceForTheOldReference() {
            FeePaymentEntity feePayment = feePayment(PaymentStatus.NOT_PAID);
            feePayment.setAmount(new BigDecimal("120.00"));
            when(feePaymentRepository.findCaseReference(OLD_REFERENCE)).thenReturn(Optional.empty());
            when(feePaymentRepository.findByServiceRequestReference(OLD_REFERENCE)).thenReturn(Optional.empty());
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(OLD_REFERENCE))
                .thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findById(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            PaymentCallbackStrategy strategy = mock(PaymentCallbackStrategy.class);
            when(paymentCallbackStrategyFactory.getStrategy(CLAIM)).thenReturn(strategy);

            underTest.processPaymentResponse(callback(OLD_REFERENCE, PaymentStatus.PAID, "PAY-1"));

            assertThat(feePayment.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
            assertThat(feePayment.getPaidServiceRequestReference()).isEqualTo(OLD_REFERENCE);
            assertThat(feePayment.getExternalReference()).isEqualTo("PAY-1");
            assertThat(feePayment.getAmount()).isEqualByComparingTo("120.00");
            assertThat(feePayment.getPaidAmount()).isEqualByComparingTo("100.00");
            verify(strategy).handle(any(PaymentStatusCallback.class), eq(feePayment), eq("PENDING_CASE_ISSUED"));
            verify(feePaymentRepository).findByIdForUpdate(FEE_PAYMENT_ID);
            verify(feePaymentRepository).save(feePayment);
        }

        @Test
        void shouldNotRunTheHandlerAgainForASecondPaidCallbackOnTheCurrentReference() {
            FeePaymentEntity feePayment = feePayment(PaymentStatus.PAID);
            feePayment.setExternalReference("PAY-1");
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(CURRENT_REFERENCE))
                .thenReturn(Optional.of(feePayment));

            underTest.processPaymentResponse(callback(CURRENT_REFERENCE, PaymentStatus.PAID, "PAY-2"));

            verify(paymentCallbackStrategyFactory, never()).getStrategy(any());
            verify(feePaymentRepository, never()).save(any());
            assertThat(feePayment.getExternalReference()).isEqualTo("PAY-1");
        }

        @Test
        void shouldNotRunTheHandlerAgainForASecondPaidCallbackOnTheOldReference() {
            FeePaymentEntity feePayment = feePayment(PaymentStatus.PAID);
            feePayment.setExternalReference("PAY-1");
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(OLD_REFERENCE))
                .thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));

            underTest.processPaymentResponse(callback(OLD_REFERENCE, PaymentStatus.PAID, "PAY-2"));

            verify(feePaymentRepository).findByIdForUpdate(FEE_PAYMENT_ID);
            verify(paymentCallbackStrategyFactory, never()).getStrategy(any());
            verify(feePaymentRepository, never()).save(any());
            assertThat(feePayment.getExternalReference()).isEqualTo("PAY-1");
        }

        @Test
        void shouldIgnoreARepeatedPaidCallbackForTheOldReference() {
            FeePaymentEntity feePayment = feePayment(PaymentStatus.PAID);
            feePayment.setExternalReference("PAY-1");
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(OLD_REFERENCE))
                .thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));

            underTest.processPaymentResponse(callback(OLD_REFERENCE, PaymentStatus.PAID, "PAY-1"));

            verify(feePaymentRepository).findByIdForUpdate(FEE_PAYMENT_ID);
            verify(paymentCallbackStrategyFactory, never()).getStrategy(any());
            verify(feePaymentRepository, never()).save(any());
            assertThat(feePayment.getExternalReference()).isEqualTo("PAY-1");
        }

        @Test
        void shouldCreateACardPaymentForTheOldReferenceAgainstTheSameRow() {
            FeePaymentEntity feePayment = FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .serviceRequestReference(CURRENT_REFERENCE)
                .paymentStatus(PaymentStatus.NOT_PAID)
                .build();
            when(feePaymentRepository.findByServiceRequestReference(OLD_REFERENCE)).thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findById(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            when(paymentsClient.createGovPayCardPaymentRequest(anyString(), anyString(),
                                                               any(CardPaymentServiceRequestDTO.class)))
                .thenReturn(CardPaymentServiceRequestResponse.builder().paymentReference("pay").build());

            underTest.createPaymentRequest(OLD_REFERENCE, CreateCardPaymentRequest.builder()
                .amount(new BigDecimal("10.99"))
                .language("en")
                .returnUrl("return")
                .build());

            verify(feePaymentRepository).findById(FEE_PAYMENT_ID);
            verify(paymentsClient).createGovPayCardPaymentRequest(
                eq(OLD_REFERENCE), eq(SYSTEM_USER_BEARER), any(CardPaymentServiceRequestDTO.class));
        }

        @Test
        void shouldCreateAPbaPaymentForTheOldReferenceAgainstTheSameRow() {
            String authToken = "token";
            String uid = "uid";
            when(idamAuthenticator.validateAuthToken(authToken)).thenReturn(user);
            when(user.getUserDetails()).thenReturn(userDetails);
            when(userDetails.getUid()).thenReturn(uid);
            FeePaymentEntity feePayment = FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .serviceRequestReference(CURRENT_REFERENCE)
                .paymentStatus(PaymentStatus.NOT_PAID)
                .build();
            when(feePaymentRepository.findByServiceRequestReference(OLD_REFERENCE)).thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findById(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            when(paymentsClient.createPbaPayment(any(), anyString(), any(PBAServiceRequestDTO.class)))
                .thenReturn(PBAServiceRequestResponse.builder().paymentReference("pay").build());

            underTest.createPbaPaymentRequest(authToken, OLD_REFERENCE, PbaPaymentRequest.builder()
                .amount(new BigDecimal("1"))
                .pbaAccount("pba123")
                .customerReference("customerRef")
                .build());

            verify(feePaymentRepository).findById(FEE_PAYMENT_ID);
            verify(paymentsClient).createPbaPayment(
                eq(OLD_REFERENCE), eq(SYSTEM_USER_BEARER), any(PBAServiceRequestDTO.class));
        }

        @Test
        void shouldResolveANonPaidCallbackForTheOldReference() {
            FeePaymentEntity feePayment = feePayment(PaymentStatus.NOT_PAID);
            when(feePaymentRepository.findByServiceRequestReferenceForUpdate(OLD_REFERENCE))
                .thenReturn(Optional.empty());
            when(supersededReferenceRepository.findByServiceRequestReference(OLD_REFERENCE))
                .thenReturn(Optional.of(superseded()));
            when(feePaymentRepository.findByIdForUpdate(FEE_PAYMENT_ID)).thenReturn(Optional.of(feePayment));
            PaymentCallbackStrategy strategy = mock(PaymentCallbackStrategy.class);
            when(paymentCallbackStrategyFactory.getStrategy(CLAIM)).thenReturn(strategy);

            underTest.processPaymentResponse(callback(OLD_REFERENCE, PaymentStatus.NOT_PAID, "PAY-1"));

            verify(feePaymentRepository).findByIdForUpdate(FEE_PAYMENT_ID);
            verify(strategy).handle(any(PaymentStatusCallback.class), eq(feePayment), isNull());
            verify(feePaymentRepository).save(feePayment);
            assertThat(feePayment.getExternalReference()).isEqualTo("PAY-1");
            assertThat(feePayment.getPaymentStatus()).isEqualTo(PaymentStatus.NOT_PAID);
        }

        private FeePaymentEntity feePayment(PaymentStatus status) {
            return FeePaymentEntity.builder()
                .id(FEE_PAYMENT_ID)
                .claim(ClaimEntity.builder()
                           .pcsCase(PcsCaseEntity.builder().caseReference(1234L).build())
                           .build())
                .serviceRequestReference(CURRENT_REFERENCE)
                .paymentStatus(status)
                .paymentCallbackHandlerType(CLAIM)
                .build();
        }

        private FeePaymentSupersededReferenceEntity superseded() {
            return FeePaymentSupersededReferenceEntity.builder()
                .feePaymentId(FEE_PAYMENT_ID)
                .serviceRequestReference(OLD_REFERENCE)
                .feeAmount(new BigDecimal("100.00"))
                .build();
        }

        private PaymentStatusCallback callback(String reference, PaymentStatus status, String paymentReference) {
            return PaymentStatusCallback.builder()
                .serviceRequestReference(reference)
                .serviceRequestStatus(status.getValue())
                .payment(Payment.builder().paymentReference(paymentReference).build())
                .build();
        }
    }

    private void stubPcsCaseEntity() {
        ClaimPartyEntity claimPartyEntity = claimPartyEntity();
        setupPcsCase(claimPartyEntity);
    }

    private void paymentsClientDependencies(FeeDetails feeDetails) {
        FeeDto mappedFee = createFeeDto(feeDetails);
        CasePaymentRequestDto casePaymentRequestDto = createCasePaymentRequestDto();
        when(paymentRequestMapper.toFeeDto(feeDetails, VOLUME)).thenReturn(mappedFee);
        when(paymentRequestMapper.toCasePaymentRequest(RESPONSIBLE_PARTY))
            .thenReturn(casePaymentRequestDto);
    }

    private PcsCaseEntity setupPcsCase(ClaimPartyEntity claimPartyEntity) {
        ClaimEntity claimEntity = ClaimEntity.builder()
                .claimParties(List.of(claimPartyEntity)).build();
        when(pcsCaseService.retrieveClaimEntity(CASE_REFERENCE)).thenReturn(claimEntity);
        return PcsCaseEntity.builder()
            .claims(List.of(claimEntity)).build();
    }

    private ClaimPartyEntity claimPartyEntity() {
        ClaimPartyEntity claimPartyEntity = mock(ClaimPartyEntity.class);
        PartyEntity partyEntity = mock(PartyEntity.class);
        lenient().when(partyEntity.getOrgName()).thenReturn(RESPONSIBLE_PARTY);
        lenient().when(claimPartyEntity.getParty()).thenReturn(partyEntity);
        return claimPartyEntity;
    }

    private CasePaymentRequestDto createCasePaymentRequestDto() {
        return CasePaymentRequestDto.builder().action("payment").responsibleParty(RESPONSIBLE_PARTY).build();
    }

    private PaymentServiceResponse createPaymentServiceResponse() {
        return PaymentServiceResponse.builder().serviceRequestReference(SERVICE_REQUEST_REFERENCE).build();
    }

    private FeeDto createFeeDto(FeeDetails feeDetails) {
        return new PaymentRequestMapper().toFeeDto(feeDetails, VOLUME);
    }

    private void assertServiceRequestCreation(FeesAndPayTaskData feesAndPayTaskData,
                                              PaymentServiceResponse result) {
        assertThat(result).isNotNull();
        assertThat(result.getServiceRequestReference()).isEqualTo(SERVICE_REQUEST_REFERENCE);

        verify(paymentsClient).createServiceRequest(eq(SYSTEM_USER_BEARER), createServiceRequestCaptor.capture());
        CreateServiceRequestDTO sent = createServiceRequestCaptor.getValue();

        assertCreateServiceRequestDTO(feesAndPayTaskData, sent);
    }

    private void assertCreateServiceRequestDTO(FeesAndPayTaskData feesAndPayTaskData, CreateServiceRequestDTO sent) {
        assertThat(sent.getCallBackUrl()).isEqualTo(CALLBACK_URL);
        assertThat(sent.getHmctsOrgId()).isEqualTo(HMCTS_ORG_ID);
        assertThat(sent.getCaseReference()).isEqualTo(String.valueOf(CASE_REFERENCE));
        assertThat(sent.getCcdCaseNumber()).isEqualTo(CCD_CASE_NUMBER);
        assertThat(sent.getFees()).isNotNull();
        assertThat(sent.getFees()).hasSize(1);
        assertThat(sent.getFees()[0]).isEqualTo(createFeeDto(feesAndPayTaskData.getFeeDetails()));
    }

    private static <T> void setPrivateField(T object, String fieldName, Object value) {
        try {
            var field = PaymentService.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(object, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set private field", e);
        }
    }

    private FeesAndPayTaskData createFeesAndPayTaskData(FeeDetails feeDetails) {
        return FeesAndPayTaskData.builder()
            .caseReference(222)
            .ccdCaseNumber(CCD_CASE_NUMBER)
            .feeDetails(feeDetails)
            .caseReference(CASE_REFERENCE)
            .volume(VOLUME)
            .responsiblePartyId(RESPONSIBLE_PARTY_ID)
            .responsiblePartyName(RESPONSIBLE_PARTY)
            .paymentCallbackHandlerType(CLAIM)
            .build();
    }

    private FeeDetails createFeeDetails() {
        return FeeDetails.builder().feeAmount(CALCULATED_AMOUNT)
            .code("FEE123")
            .build();
    }

    @Nested
    @DisplayName("Refresh unpaid service requests")
    class RefreshUnpaidServiceRequests {

        @BeforeEach
        void emptyQueues() {
            lenient().when(self.getObject()).thenReturn(proxiedPaymentService);
            when(feePaymentRepository.findUnpaidUnissuedClaimPayments(
                PaymentCallbackHandlerType.CLAIM, PaymentStatus.NOT_PAID)).thenReturn(List.of());
            when(feePaymentRepository.findUnpaidPendingCounterClaimPayments(
                PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE,
                CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED,
                PaymentStatus.NOT_PAID)).thenReturn(List.of());
            when(feePaymentRepository.findUnpaidPendingGeneralApplicationPayments(
                PaymentCallbackHandlerType.GEN_APP_ISSUE,
                GenAppState.PENDING_GEN_APP_ISSUED,
                PaymentStatus.NOT_PAID)).thenReturn(List.of());
        }

        @Test
        void shouldReplaceAnUnissuedClaimWhenTheFeeHasChanged() {
            FeePaymentEntity payment = FeePaymentEntity.builder()
                .serviceRequestReference("SR-CLAIM")
                .amount(new BigDecimal("404.00"))
                .build();
            FeeDetails current = FeeDetails.builder().feeAmount(new BigDecimal("455.00")).code("FEE").build();
            when(feePaymentRepository.findUnpaidUnissuedClaimPayments(
                PaymentCallbackHandlerType.CLAIM, PaymentStatus.NOT_PAID)).thenReturn(List.of(payment));
            when(feeService.getFee(FeeType.CASE_ISSUE_FEE)).thenReturn(current);

            underTest.refreshUnpaidServiceRequests();

            verify(proxiedPaymentService).replaceUnpaidServiceRequest(payment, current);
        }

        @Test
        void shouldLeaveAClaimUnchangedWhenTheFeeMatches() {
            FeePaymentEntity payment = FeePaymentEntity.builder()
                .serviceRequestReference("SR-CLAIM")
                .amount(new BigDecimal("404.00"))
                .build();
            when(feePaymentRepository.findUnpaidUnissuedClaimPayments(
                PaymentCallbackHandlerType.CLAIM, PaymentStatus.NOT_PAID)).thenReturn(List.of(payment));
            when(feeService.getFee(FeeType.CASE_ISSUE_FEE))
                .thenReturn(FeeDetails.builder().feeAmount(new BigDecimal("404.00")).code("FEE").build());

            underTest.refreshUnpaidServiceRequests();

            verify(proxiedPaymentService, never()).replaceUnpaidServiceRequest(any(), any());
        }

        @Test
        void shouldKeepRefreshingAfterACounterclaimFeeLookupFails() {
            UUID counterClaimId = UUID.randomUUID();
            UUID genAppId = UUID.randomUUID();
            FeePaymentEntity counterClaimPayment = FeePaymentEntity.builder()
                .serviceRequestReference("SR-CC")
                .amount(new BigDecimal("404.00"))
                .relatedEntityId(counterClaimId)
                .build();
            FeePaymentEntity genAppPayment = FeePaymentEntity.builder()
                .serviceRequestReference("SR-GA")
                .amount(new BigDecimal("167.00"))
                .relatedEntityId(genAppId)
                .build();
            CounterClaimEntity counterClaim = CounterClaimEntity.builder()
                .id(counterClaimId)
                .claimType(CounterClaimType.PAYMENT_OR_COMPENSATION)
                .build();
            GenAppEntity genApp = GenAppEntity.builder().id(genAppId).build();
            FeeDetails current = FeeDetails.builder().feeAmount(new BigDecimal("332.00")).code("FEE").build();
            when(feePaymentRepository.findUnpaidPendingCounterClaimPayments(
                PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE,
                CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED,
                PaymentStatus.NOT_PAID)).thenReturn(List.of(counterClaimPayment));
            when(feePaymentRepository.findUnpaidPendingGeneralApplicationPayments(
                PaymentCallbackHandlerType.GEN_APP_ISSUE,
                GenAppState.PENDING_GEN_APP_ISSUED,
                PaymentStatus.NOT_PAID)).thenReturn(List.of(genAppPayment));
            when(counterClaimRepository.findAllById(any())).thenReturn(List.of(counterClaim));
            when(genAppRepository.findAllById(any())).thenReturn(List.of(genApp));
            when(counterClaimFeeCalculator.getFeeDetails(any())).thenThrow(new RuntimeException("fees down"));
            when(genAppFeeCalculator.getApplicationFeeDetails(genApp)).thenReturn(Optional.of(current));

            underTest.refreshUnpaidServiceRequests();

            verify(proxiedPaymentService).replaceUnpaidServiceRequest(genAppPayment, current);
            verify(proxiedPaymentService, never()).replaceUnpaidServiceRequest(eq(counterClaimPayment), any());
        }
    }

}
