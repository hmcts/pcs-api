package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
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
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentSupersededReferenceEntity;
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
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;
import uk.gov.hmcts.reform.pcs.exception.PartyNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.mapper.PaymentRequestMapper;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CardPaymentStatusResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentRequest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatus;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentStatusCallback;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaAccountsResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaPaymentRequest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PbaPaymentResponse;
import uk.gov.hmcts.reform.pcs.idam.IdamAuthenticator;
import uk.gov.hmcts.reform.pcs.idam.User;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class PaymentService {

    private static final Duration REPLACEMENT_PENDING_MAX_AGE = Duration.ofHours(1);

    private final PaymentsClient paymentsClient;
    private final PaymentRequestMapper paymentRequestMapper;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    private final FeePaymentRepository feePaymentRepository;
    private final FeePaymentSupersededReferenceRepository supersededReferenceRepository;
    private final PcsCaseService pcsCaseService;
    private final PaymentCallbackStrategyFactory paymentCallbackStrategyFactory;
    private final ObjectMapper objectMapper;
    private final OrganisationService organisationService;
    private final IdamAuthenticator idamAuthenticator;
    private final SystemEventExecutor systemEventExecutor;
    private final TransactionTemplate transactionTemplate;
    private final EntityManager entityManager;
    private final FeeService feeService;
    private final CounterClaimFeeCalculator counterClaimFeeCalculator;
    private final GenAppFeeCalculator genAppFeeCalculator;
    private final CounterClaimRepository counterClaimRepository;
    private final GenAppRepository genAppRepository;
    private final PartyService partyService;
    private final ObjectProvider<PaymentService> self;

    @Value("${payments.api.callback-url}")
    private String callbackUrl;

    @Value("${payments.params.hmctsOrgId}")
    private String hmctsOrgId;

    public PaymentService(PaymentsClient paymentsClient, PaymentRequestMapper paymentRequestMapper,
        @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUpdateUserTokenProvider,
        FeePaymentRepository feePaymentRepository,
        FeePaymentSupersededReferenceRepository supersededReferenceRepository,
        PcsCaseService pcsCaseService,
        PaymentCallbackStrategyFactory paymentCallbackStrategyFactory, ObjectMapper objectMapper,
                          OrganisationService organisationService,
                          IdamAuthenticator idamAuthenticator,
                          SystemEventExecutor systemEventExecutor,
                          TransactionTemplate transactionTemplate,
                          EntityManager entityManager,
                          FeeService feeService,
                          CounterClaimFeeCalculator counterClaimFeeCalculator,
                          GenAppFeeCalculator genAppFeeCalculator,
                          CounterClaimRepository counterClaimRepository,
                          GenAppRepository genAppRepository,
                          PartyService partyService,
                          ObjectProvider<PaymentService> self) {
        this.paymentsClient = paymentsClient;
        this.paymentRequestMapper = paymentRequestMapper;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
        this.feePaymentRepository = feePaymentRepository;
        this.supersededReferenceRepository = supersededReferenceRepository;
        this.pcsCaseService = pcsCaseService;
        this.paymentCallbackStrategyFactory = paymentCallbackStrategyFactory;
        this.objectMapper = objectMapper;
        this.organisationService = organisationService;
        this.idamAuthenticator = idamAuthenticator;
        this.systemEventExecutor = systemEventExecutor;
        this.transactionTemplate = transactionTemplate;
        this.entityManager = entityManager;
        this.feeService = feeService;
        this.counterClaimFeeCalculator = counterClaimFeeCalculator;
        this.genAppFeeCalculator = genAppFeeCalculator;
        this.counterClaimRepository = counterClaimRepository;
        this.genAppRepository = genAppRepository;
        this.partyService = partyService;
        this.self = self;
    }

    public record OutstandingFee(String serviceRequestReference, BigDecimal feeAmount) {
    }

    public record ReplacementPlan(boolean proceed, String serviceRequestReference, FeesAndPayTaskData taskData) {
    }

    /**
     * Creates a service request in the Payments API for the given case and fee details.
     * Steps:
     * 1) Maps the provided fee and volume to a Payments {@link FeeDto}.
     * 2) Builds a {@link CasePaymentRequestDto}.
     * 3) Constructs a {@link CreateServiceRequestDTO} including callback URL and HMCTS org ID.
     * 4) Calls {@link PaymentsClient#createServiceRequest(String, CreateServiceRequestDTO)} using the system user
     * token.
     *
     * @param feesAndPayTaskData Holds all the details for the payment to be made and stored
     * @return {@link PaymentServiceResponse} containing the service request reference
     */
    @Transactional
    public PaymentServiceResponse createServiceRequest(FeesAndPayTaskData feesAndPayTaskData) {
        log.info("Building payload for caseReference: {}", feesAndPayTaskData);
        String taskData = writeAsString(feesAndPayTaskData);
        PaymentServiceResponse paymentServiceResponse = requestServiceRequest(feesAndPayTaskData);
        long caseReference = feesAndPayTaskData.getCaseReference();
        ClaimEntity claimEntity = pcsCaseService.retrieveClaimEntity(caseReference);
        log.info("Response received for caseReference: {} - Response : {}", caseReference, paymentServiceResponse);
        saveNewFeePayment(taskData, feesAndPayTaskData, claimEntity,
                          paymentServiceResponse.getServiceRequestReference());
        return paymentServiceResponse;
    }

    /**
     * Raises a new service request for an unpaid fee and points the existing row at it.
     * The previous reference is kept so a payment against it still finds this row.
     * A paid or partially paid row is left unchanged, as is a row whose amount already matches.
     * A replacement is committed as pending before Payments is called. A marker newer than an hour
     * blocks another request. An older marker is cleared and the replacement is tried again.
     * When the stored task data cannot be read, or Payments cannot create the new request, the
     * current reference is returned.
     */
    public String replaceUnpaidServiceRequest(FeePaymentEntity feePayment, FeeDetails feeDetails) {
        ReplacementPlan plan = self.getObject().beginReplacement(feePayment.getId(), feeDetails);
        if (!plan.proceed()) {
            return plan.serviceRequestReference();
        }
        PaymentServiceResponse paymentServiceResponse;
        try {
            paymentServiceResponse = requestServiceRequest(plan.taskData());
        } catch (RuntimeException e) {
            log.warn("Could not raise a new service request for {}. The current one will be used",
                     plan.serviceRequestReference(), e);
            self.getObject().clearReplacementPending(feePayment.getId());
            return plan.serviceRequestReference();
        }
        String newReference = paymentServiceResponse.getServiceRequestReference();
        try {
            self.getObject().completeReplacement(
                feePayment.getId(), newReference, feeDetails.getFeeAmount(), writeAsString(plan.taskData()));
        } catch (RuntimeException e) {
            log.error("Service request {} for fee payment {} was raised in Payments but the fee row was not updated",
                      newReference, feePayment.getId(), e);
            throw e;
        }
        return newReference;
    }

    /**
     * Locks the fee row and commits a replacement marker before Payments is called.
     * A marker newer than an hour is left in place. An older one is cleared so the fee can move on.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public ReplacementPlan beginReplacement(Integer feePaymentId, FeeDetails feeDetails) {
        FeePaymentEntity current = lockFeePayment(feePaymentId);
        boolean clearedExpiredMarker = false;
        if (current.isReplacementPending()) {
            if (!replacementPendingHasExpired(current)) {
                log.error("Fee payment {} already has a replacement pending. Service request {} may be orphaned "
                              + "in Payments. No new request will be raised",
                          current.getId(), current.getServiceRequestReference());
                return new ReplacementPlan(false, current.getServiceRequestReference(), null);
            }
            log.error("Fee payment {} has had a replacement pending since {}. A service request may be orphaned "
                          + "in Payments. The replacement will be tried again",
                      current.getId(), current.getReplacementPendingSince());
            clearReplacementMarker(current);
            clearedExpiredMarker = true;
        }
        if (current.getPaymentStatus() == PaymentStatus.PAID
            || current.getPaymentStatus() == PaymentStatus.PARTIALLY_PAID
            || sameAmount(current.getAmount(), feeDetails.getFeeAmount())) {
            if (clearedExpiredMarker) {
                feePaymentRepository.save(current);
            }
            return new ReplacementPlan(false, current.getServiceRequestReference(), null);
        }
        FeesAndPayTaskData updated;
        try {
            updated = readTaskData(current.getTaskData()).toBuilder()
                .feeDetails(feeDetails)
                .build();
        } catch (RuntimeException e) {
            log.warn("Could not raise a new service request for {}. The current one will be used",
                     current.getServiceRequestReference(), e);
            if (clearedExpiredMarker) {
                feePaymentRepository.save(current);
            }
            return new ReplacementPlan(false, current.getServiceRequestReference(), null);
        }
        current.setReplacementPending(true);
        current.setReplacementPendingSince(LocalDateTime.now(ZoneOffset.UTC));
        feePaymentRepository.save(current);
        return new ReplacementPlan(true, current.getServiceRequestReference(), updated);
    }

    /**
     * Points the fee row at the new service request and records the reference it replaced.
     * The marker is cleared in the same transaction.
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void completeReplacement(Integer feePaymentId, String newReference, BigDecimal amount, String taskData) {
        FeePaymentEntity current = lockFeePayment(feePaymentId);
        if (current.getPaymentStatus() == PaymentStatus.PAID
            || current.getPaymentStatus() == PaymentStatus.PARTIALLY_PAID) {
            log.error("Fee payment {} was paid before service request {} could be stored. "
                          + "That request is orphaned in Payments and needs a refund",
                      feePaymentId, newReference);
            clearReplacementMarker(current);
            feePaymentRepository.save(current);
            return;
        }
        String previousReference = current.getServiceRequestReference();
        if (previousReference != null && !previousReference.isBlank() && !previousReference.equals(newReference)) {
            supersededReferenceRepository.save(FeePaymentSupersededReferenceEntity.builder()
                                                   .feePaymentId(current.getId())
                                                   .serviceRequestReference(previousReference)
                                                   .feeAmount(current.getAmount())
                                                   .build());
        }
        current.setServiceRequestReference(newReference);
        current.setAmount(amount);
        current.setTaskData(taskData);
        clearReplacementMarker(current);
        feePaymentRepository.save(current);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void clearReplacementPending(Integer feePaymentId) {
        FeePaymentEntity current = lockFeePayment(feePaymentId);
        clearReplacementMarker(current);
        feePaymentRepository.save(current);
    }

    private static void clearReplacementMarker(FeePaymentEntity current) {
        current.setReplacementPending(false);
        current.setReplacementPendingSince(null);
    }

    private static boolean replacementPendingHasExpired(FeePaymentEntity current) {
        LocalDateTime since = current.getReplacementPendingSince();
        return since == null
            || since.isBefore(LocalDateTime.now(ZoneOffset.UTC).minus(REPLACEMENT_PENDING_MAX_AGE));
    }

    private FeePaymentEntity lockFeePayment(Integer feePaymentId) {
        FeePaymentEntity current = feePaymentRepository.findByIdForUpdate(feePaymentId)
            .orElseThrow(() -> new FeePaymentNotFoundException(
                "No fee payment entity found for id " + feePaymentId));
        entityManager.refresh(current);
        return current;
    }

    /**
     * Points unpaid pending service requests at the current fee. The fee cache has already been
     * refreshed. Calls {@link #replaceUnpaidServiceRequest} through the Spring proxy so each
     * replacement keeps its own transaction. One failure leaves that request unchanged.
     */
    public void refreshUnpaidServiceRequests() {
        refreshEach(feePaymentRepository.findUnpaidUnissuedClaimPayments(
            PaymentCallbackHandlerType.CLAIM, PaymentStatus.NOT_PAID), this::refreshClaim);
        refreshCounterClaims();
        refreshGeneralApplications();
    }

    /**
     * The fee stored for the caller's pending general application. Does not look up the Fee Register.
     */
    public OutstandingFee outstandingGeneralApplicationFee(long caseReference, String idamUserId) {
        PartyEntity party = findParty(caseReference, idamUserId);
        GenAppEntity genApp = genAppRepository
            .findFirstByPcsCaseCaseReferenceAndPartyIdAndStateOrderByApplicationSubmittedDateDesc(
                caseReference, party.getId(), GenAppState.PENDING_GEN_APP_ISSUED)
            .orElseThrow(() -> notFound(caseReference));
        FeePaymentEntity feePayment = feePaymentRepository.findByRelatedEntityId(genApp.getId())
            .filter(this::hasPayableServiceRequest)
            .orElseThrow(() -> notFound(caseReference));
        return new OutstandingFee(feePayment.getServiceRequestReference(), feePayment.getAmount());
    }

    private void refreshCounterClaims() {
        List<FeePaymentEntity> payments = feePaymentRepository.findUnpaidPendingCounterClaimPayments(
            PaymentCallbackHandlerType.COUNTER_CLAIM_ISSUE,
            CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED,
            PaymentStatus.NOT_PAID
        );
        if (payments.isEmpty()) {
            return;
        }
        Map<UUID, CounterClaimEntity> counterClaims = counterClaimRepository.findAllById(relatedIds(payments)).stream()
            .collect(Collectors.toMap(CounterClaimEntity::getId, Function.identity()));
        refreshEach(payments, payment -> refreshCounterClaim(payment, counterClaims.get(payment.getRelatedEntityId())));
    }

    private void refreshGeneralApplications() {
        List<FeePaymentEntity> payments = feePaymentRepository.findUnpaidPendingGeneralApplicationPayments(
            PaymentCallbackHandlerType.GEN_APP_ISSUE,
            GenAppState.PENDING_GEN_APP_ISSUED,
            PaymentStatus.NOT_PAID
        );
        if (payments.isEmpty()) {
            return;
        }
        Map<UUID, GenAppEntity> applications = genAppRepository.findAllById(relatedIds(payments)).stream()
            .collect(Collectors.toMap(GenAppEntity::getId, Function.identity()));
        refreshEach(payments, payment -> refreshGeneralApplication(
            payment, applications.get(payment.getRelatedEntityId())));
    }

    private void refreshEach(List<FeePaymentEntity> payments, Consumer<FeePaymentEntity> refresh) {
        for (FeePaymentEntity payment : payments) {
            try {
                refresh.accept(payment);
            } catch (RuntimeException e) {
                log.error("Could not refresh the fee for service request {}",
                          payment.getServiceRequestReference(), e);
            }
        }
    }

    private void refreshClaim(FeePaymentEntity payment) {
        replaceIfAmountDiffers(payment, feeService.getFee(FeeType.CASE_ISSUE_FEE));
    }

    private void refreshCounterClaim(FeePaymentEntity payment, CounterClaimEntity counterClaim) {
        if (counterClaim == null || counterClaim.getClaimType() == null) {
            return;
        }
        replaceIfAmountDiffers(payment, counterClaimFeeCalculator.getFeeDetails(toFeeLookupClaim(counterClaim)));
    }

    private void refreshGeneralApplication(FeePaymentEntity payment, GenAppEntity genApp) {
        if (genApp == null) {
            return;
        }
        genAppFeeCalculator.getApplicationFeeDetails(genApp)
            .ifPresent(fee -> replaceIfAmountDiffers(payment, fee));
    }

    private void replaceIfAmountDiffers(FeePaymentEntity payment, FeeDetails current) {
        if (current.getFeeAmount() == null || sameAmount(payment.getAmount(), current.getFeeAmount())) {
            return;
        }
        self.getObject().replaceUnpaidServiceRequest(payment, current);
    }

    private PartyEntity findParty(long caseReference, String idamUserId) {
        try {
            return partyService.getPartyEntityByIdamId(idamUserId, caseReference);
        } catch (PartyNotFoundException e) {
            log.info("No party for a general application payment on case {}", caseReference, e);
            throw notFound(caseReference);
        }
    }

    private boolean hasPayableServiceRequest(FeePaymentEntity feePayment) {
        String serviceRequestReference = feePayment.getServiceRequestReference();
        return serviceRequestReference != null
            && !serviceRequestReference.isBlank()
            && feePayment.getAmount() != null
            && feePayment.getPaymentStatus() != PaymentStatus.PAID
            && feePayment.getPaymentStatus() != PaymentStatus.PARTIALLY_PAID;
    }

    private static FeePaymentNotFoundException notFound(long caseReference) {
        return new FeePaymentNotFoundException(
            "No outstanding general application payment found for case " + caseReference);
    }

    private static List<UUID> relatedIds(List<FeePaymentEntity> payments) {
        return payments.stream().map(FeePaymentEntity::getRelatedEntityId).filter(Objects::nonNull).toList();
    }

    private static CounterClaim toFeeLookupClaim(CounterClaimEntity counterClaim) {
        return CounterClaim.builder()
            .claimType(counterClaim.getClaimType())
            .isClaimAmountKnown(counterClaim.getIsClaimAmountKnown())
            .claimAmount(counterClaim.getClaimAmount())
            .estimatedMaxClaimAmount(counterClaim.getEstimatedMaxClaimAmount())
            .build();
    }

    private static boolean sameAmount(BigDecimal stored, BigDecimal current) {
        return stored != null && current != null && stored.compareTo(current) == 0;
    }

    private PaymentServiceResponse requestServiceRequest(FeesAndPayTaskData feesAndPayTaskData) {
        FeeDto feeDto = paymentRequestMapper.toFeeDto(feesAndPayTaskData.getFeeDetails(),
                                                      feesAndPayTaskData.getVolume());
        CasePaymentRequestDto casePaymentRequest = paymentRequestMapper.toCasePaymentRequest(
            feesAndPayTaskData.getResponsiblePartyName());

        long caseReference = feesAndPayTaskData.getCaseReference();
        CreateServiceRequestDTO requestDto = CreateServiceRequestDTO.builder()
            .callBackUrl(callbackUrl)
            .casePaymentRequest(casePaymentRequest)
            .caseReference(String.valueOf(caseReference))
            .ccdCaseNumber(feesAndPayTaskData.getCcdCaseNumber())
            .fees(new FeeDto[]{feeDto})
            .hmctsOrgId(hmctsOrgId)
            .build();
        log.info("Calling ServiceCreateRequest with callback url: {} using hmctsOrgId: {} for caseReference: {}",
                 callbackUrl, hmctsOrgId, caseReference);
        return paymentsClient.createServiceRequest(systemUpdateUserTokenProvider.getAuthToken(), requestDto);
    }

    public CreateCardPaymentResponse createPaymentRequest(String serviceRequestReference,
                                                          CreateCardPaymentRequest createCardPaymentRequest) {

        FeePaymentEntity feePaymentEntity = getFeePayment(serviceRequestReference);

        CardPaymentServiceRequestDTO paymentRequest = CardPaymentServiceRequestDTO.builder()
            .amount(createCardPaymentRequest.getAmount())
            .language(toGovPayLanguage(createCardPaymentRequest.getLanguage()))
            .returnUrl(createCardPaymentRequest.getReturnUrl())
            .build();

        verifyNotPaidFee(feePaymentEntity.getPaymentStatus(), serviceRequestReference);

        CardPaymentServiceRequestResponse govPayCardPaymentResponse = paymentsClient.createGovPayCardPaymentRequest(
            serviceRequestReference,
            systemUpdateUserTokenProvider.getAuthToken(),
            paymentRequest
        );

        return CreateCardPaymentResponse.builder()
            .paymentReference(govPayCardPaymentResponse.getPaymentReference())
            .status(govPayCardPaymentResponse.getStatus())
            .nextUrl(govPayCardPaymentResponse.getNextUrl())
            .build();
    }

    /**
     * Payments API only switches GOV.UK Pay to Welsh for an exact "cy"; anything else falls back to English.
     */
    private static String toGovPayLanguage(String language) {
        return "cy".equalsIgnoreCase(language) || "welsh".equalsIgnoreCase(language) ? "cy" : "en";
    }

    public CardPaymentStatusResponse getPaymentStatus(String internalReference) {
        PaymentDto govPayCardPaymentStatus = paymentsClient.getGovPayCardPaymentStatusWithCallback(
            internalReference,
            systemUpdateUserTokenProvider.getAuthToken()
        );

        return CardPaymentStatusResponse.builder()
            .status(govPayCardPaymentStatus.getStatus())
            .build();
    }

    public PbaAccountsResponse getPbaAccounts(String authToken) {
        User user = idamAuthenticator.validateAuthToken(authToken);

        List<String> pbaAccounts = organisationService
            .getOrganisationPaymentAccount(user.getUserDetails().getUid());

        return PbaAccountsResponse.builder()
            .pbaAccounts(pbaAccounts != null ? pbaAccounts : List.of())
            .build();
    }

    public PbaPaymentResponse createPbaPaymentRequest(String authToken, String serviceRequestReference,
                                                             PbaPaymentRequest pbaPaymentRequest) {
        User user = idamAuthenticator.validateAuthToken(authToken);

        FeePaymentEntity feePaymentEntity = getFeePayment(serviceRequestReference);
        verifyNotPaidFee(feePaymentEntity.getPaymentStatus(), serviceRequestReference);

        String organisationName = organisationService.getOrganisationName(user.getUserDetails().getUid());

        PBAServiceRequestDTO paymentRequest = PBAServiceRequestDTO.builder()
            .accountNumber(pbaPaymentRequest.getPbaAccount())
            .amount(pbaPaymentRequest.getAmount())
            .customerReference(pbaPaymentRequest.getCustomerReference())
            .idempotencyKey(serviceRequestReference)
            .organisationName(organisationName)
            .build();

        PBAServiceRequestResponse pbaPaymentResponse = paymentsClient.createPbaPayment(
            serviceRequestReference,
            systemUpdateUserTokenProvider.getAuthToken(),
            paymentRequest
        );

        return PbaPaymentResponse.builder()
            .paymentReference(pbaPaymentResponse.getPaymentReference())
            .status(pbaPaymentResponse.getStatus())
            .dateCreated(pbaPaymentResponse.getDateCreated())
            .build();
    }

    private String writeAsString(FeesAndPayTaskData feesAndPayTaskData) {
        try {
            return objectMapper.writeValueAsString(feesAndPayTaskData);
        } catch (IOException e) {
            throw new PaymentException("Unable to write to json the FeesAndPayTaskData", e);
        }
    }

    private FeesAndPayTaskData readTaskData(String taskData) {
        try {
            return objectMapper.readValue(taskData, FeesAndPayTaskData.class);
        } catch (IOException e) {
            throw new PaymentException("Unable to read the FeesAndPayTaskData", e);
        }
    }

    public void processPaymentResponse(PaymentStatusCallback paymentStatusCallback) {
        log.info("PaymentStatusCallback status: {}", paymentStatusCallback.getServiceRequestStatus());

        if (PaymentStatus.PAID.getValue().equalsIgnoreCase(paymentStatusCallback.getServiceRequestStatus())) {
            String serviceRequestReference = paymentStatusCallback.getServiceRequestReference();
            Optional<Long> caseReference = caseReferenceFor(serviceRequestReference);
            if (caseReference.isEmpty()) {
                log.error("Unable to find a payment with the service request reference : {}", serviceRequestReference);
                return;
            }
            if (feePaymentRepository.existsByServiceRequestReferenceAndPaymentStatusAndExternalReference(
                serviceRequestReference, PaymentStatus.PAID, paymentStatusCallback.getPaymentReference())) {
                log.info("Payment {} already recorded as paid for service request reference : {}",
                         paymentStatusCallback.getPaymentReference(), serviceRequestReference);
                return;
            }
            systemEventExecutor.execute(caseReference.get(), UUID.randomUUID(),
                                        context -> updatePayment(paymentStatusCallback, context.currentState()));
        } else {
            transactionTemplate.executeWithoutResult(status -> updatePayment(paymentStatusCallback, null));
        }
    }

    private SystemEventResult updatePayment(PaymentStatusCallback paymentStatusCallback, String currentState) {
        return resolveFeePayment(paymentStatusCallback.getServiceRequestReference(), true)
            .map(resolved -> applyPaymentUpdate(paymentStatusCallback, resolved, currentState))
            .orElseGet(() -> {
                log.error("Unable to find a payment with the service request reference : {}",
                          paymentStatusCallback.getServiceRequestReference());
                return null;
            });
    }

    private SystemEventResult applyPaymentUpdate(PaymentStatusCallback paymentStatusCallback,
                                                  ResolvedFeePayment resolved, String currentState) {
        FeePaymentEntity feePaymentEntity = resolved.feePayment();
        if (feePaymentEntity.getPaymentStatus() == PaymentStatus.PAID) {
            if (Objects.equals(feePaymentEntity.getExternalReference(),
                               paymentStatusCallback.getPaymentReference())) {
                log.info("Payment {} already recorded as paid for service request reference : {}",
                         paymentStatusCallback.getPaymentReference(),
                         paymentStatusCallback.getServiceRequestReference());
                return null;
            }
            log.error("Fee payment {} is already paid. Payment {} for service request {} "
                          + "was not applied and needs a refund",
                      feePaymentEntity.getId(), paymentStatusCallback.getPaymentReference(),
                      paymentStatusCallback.getServiceRequestReference());
            return null;
        }
        PaymentStatus updatedStatus = PaymentStatus.fromValue(
            paymentStatusCallback.getServiceRequestStatus());
        feePaymentEntity.setExternalReference(paymentStatusCallback.getPaymentReference());
        feePaymentEntity.setPaymentStatus(updatedStatus);
        if (updatedStatus == PaymentStatus.PAID) {
            feePaymentEntity.setPaidServiceRequestReference(
                paymentStatusCallback.getServiceRequestReference());
            recordSupersededPayment(feePaymentEntity, resolved.supersededAmount(), paymentStatusCallback);
        }

        SystemEventResult result =
            callPaymentCallbackHandler(paymentStatusCallback, feePaymentEntity, currentState);

        feePaymentRepository.save(feePaymentEntity);
        return result;
    }

    private void recordSupersededPayment(FeePaymentEntity feePayment, BigDecimal supersededAmount,
                                         PaymentStatusCallback paymentStatusCallback) {
        if (supersededAmount == null) {
            return;
        }
        feePayment.setPaidAmount(supersededAmount);
        if (feePayment.getAmount() != null && supersededAmount.compareTo(feePayment.getAmount()) != 0) {
            log.warn("Fee payment {} was paid at {} for service request {} while the current fee is {}",
                     feePayment.getId(), supersededAmount,
                     paymentStatusCallback.getServiceRequestReference(), feePayment.getAmount());
        }
    }

    private SystemEventResult callPaymentCallbackHandler(PaymentStatusCallback paymentStatusCallback,
                                            FeePaymentEntity feePaymentEntity, String currentState) {

        PaymentCallbackStrategy paymentCallbackStrategy = paymentCallbackStrategyFactory
            .getStrategy(feePaymentEntity.getPaymentCallbackHandlerType());

        if (paymentCallbackStrategy != null) {
            return paymentCallbackStrategy.handle(paymentStatusCallback, feePaymentEntity, currentState);
        } else {
            log.warn("No handler found for type {}", feePaymentEntity.getPaymentCallbackHandlerType());
            return null;
        }
    }

    @Transactional
    public void saveNewFeePayment(String feesAndPayTaskDataAsString, FeesAndPayTaskData feesAndPayTaskData,
                                  ClaimEntity claimEntity, String serviceRequestReference) {
        log.info("Saving New Fee Payment for the case: {} with serviceRequestReference: {}",
                 feesAndPayTaskData.getCaseReference(), serviceRequestReference);

        FeePaymentEntity feePaymentEntity = FeePaymentEntity.builder()
            .claim(claimEntity)
            .serviceRequestReference(serviceRequestReference)
            .amount(feesAndPayTaskData.getFeeDetails().getFeeAmount())
            .paymentCallbackHandlerType(feesAndPayTaskData.getPaymentCallbackHandlerType())
            .taskData(feesAndPayTaskDataAsString)
            .relatedEntityId(feesAndPayTaskData.getRelatedEntityId())
            .build();
        feePaymentRepository.save(feePaymentEntity);
    }

    private Optional<Long> caseReferenceFor(String serviceRequestReference) {
        Optional<Long> current = feePaymentRepository.findCaseReference(serviceRequestReference);
        if (current.isPresent()) {
            return current;
        }
        return resolveFeePayment(serviceRequestReference, false)
            .map(resolved -> resolved.feePayment().getClaim().getPcsCase().getCaseReference());
    }

    private FeePaymentEntity getFeePayment(String serviceRequestReference) {
        return resolveFeePayment(serviceRequestReference, false)
            .map(ResolvedFeePayment::feePayment)
            .orElseThrow(
                () -> new FeePaymentNotFoundException("No fee payment entity found for " + serviceRequestReference)
            );
    }

    private Optional<ResolvedFeePayment> resolveFeePayment(String serviceRequestReference, boolean forUpdate) {
        Optional<FeePaymentEntity> current = forUpdate
            ? feePaymentRepository.findByServiceRequestReferenceForUpdate(serviceRequestReference)
            : feePaymentRepository.findByServiceRequestReference(serviceRequestReference);
        if (current.isPresent()) {
            return Optional.of(new ResolvedFeePayment(current.get(), null));
        }
        return supersededReferenceRepository.findByServiceRequestReference(serviceRequestReference)
            .flatMap(superseded -> loadFeePayment(superseded.getFeePaymentId(), forUpdate)
                .map(feePayment -> new ResolvedFeePayment(feePayment, superseded.getFeeAmount())));
    }

    private Optional<FeePaymentEntity> loadFeePayment(Integer feePaymentId, boolean forUpdate) {
        return forUpdate
            ? feePaymentRepository.findByIdForUpdate(feePaymentId)
            : feePaymentRepository.findById(feePaymentId);
    }

    private record ResolvedFeePayment(FeePaymentEntity feePayment, BigDecimal supersededAmount) {
    }

    private void verifyNotPaidFee(PaymentStatus paymentStatus, String serviceRequestReference) {
        if (paymentStatus == PaymentStatus.PAID || paymentStatus == PaymentStatus.PARTIALLY_PAID) {
            throw new IllegalStateException("Service request " + serviceRequestReference
                                                + " already has a completed status");

        }
    }

}
