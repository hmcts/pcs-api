package uk.gov.hmcts.reform.pcs.feesandpay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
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
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.feeandpay.FeePaymentRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.exception.FeePaymentNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.mapper.PaymentRequestMapper;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CardPaymentStatusResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentRequest;
import uk.gov.hmcts.reform.pcs.feesandpay.model.CreateCardPaymentResponse;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class PaymentService {

    private final PaymentsClient paymentsClient;
    private final PaymentRequestMapper paymentRequestMapper;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    private final FeePaymentRepository feePaymentRepository;
    private final PcsCaseService pcsCaseService;
    private final PaymentCallbackStrategyFactory paymentCallbackStrategyFactory;
    private final ObjectMapper objectMapper;
    private final OrganisationService organisationService;
    private final IdamAuthenticator idamAuthenticator;
    private final SystemEventExecutor systemEventExecutor;
    private final TransactionTemplate transactionTemplate;

    @Value("${payments.api.callback-url}")
    private String callbackUrl;

    @Value("${payments.params.hmctsOrgId}")
    private String hmctsOrgId;

    public PaymentService(PaymentsClient paymentsClient, PaymentRequestMapper paymentRequestMapper,
        @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUpdateUserTokenProvider,
        FeePaymentRepository feePaymentRepository, PcsCaseService pcsCaseService,
        PaymentCallbackStrategyFactory paymentCallbackStrategyFactory, ObjectMapper objectMapper,
                          OrganisationService organisationService,
                          IdamAuthenticator idamAuthenticator,
                          SystemEventExecutor systemEventExecutor,
                          TransactionTemplate transactionTemplate) {
        this.paymentsClient = paymentsClient;
        this.paymentRequestMapper = paymentRequestMapper;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
        this.feePaymentRepository = feePaymentRepository;
        this.pcsCaseService = pcsCaseService;
        this.paymentCallbackStrategyFactory = paymentCallbackStrategyFactory;
        this.objectMapper = objectMapper;
        this.organisationService = organisationService;
        this.idamAuthenticator = idamAuthenticator;
        this.systemEventExecutor = systemEventExecutor;
        this.transactionTemplate = transactionTemplate;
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
        long caseReference = feesAndPayTaskData.getCaseReference();
        String feesAndPayTaskDataAsString = writeAsString(feesAndPayTaskData);
        PaymentServiceResponse paymentServiceResponse = createServiceRequestInPayments(feesAndPayTaskData);
        ClaimEntity claimEntity = pcsCaseService.retrieveClaimEntity(caseReference);
        log.info("Response received for caseReference: {} - Response : {}", caseReference, paymentServiceResponse);
        saveNewFeePayment(feesAndPayTaskDataAsString, feesAndPayTaskData, claimEntity,
                          paymentServiceResponse.getServiceRequestReference());
        return paymentServiceResponse;
    }

    /**
     * Creates the service request in Payments and does not insert a fee_payment row.
     */
    public PaymentServiceResponse createServiceRequestInPayments(FeesAndPayTaskData feesAndPayTaskData) {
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

    public void processPaymentResponse(PaymentStatusCallback paymentStatusCallback) {
        log.info("PaymentStatusCallback status: {}", paymentStatusCallback.getServiceRequestStatus());

        if (PaymentStatus.PAID.getValue().equalsIgnoreCase(paymentStatusCallback.getServiceRequestStatus())) {
            String serviceRequestReference = paymentStatusCallback.getServiceRequestReference();
            Optional<Long> caseReference = feePaymentRepository.findCaseReference(serviceRequestReference);
            if (caseReference.isEmpty()) {
                logUnknownServiceRequest(serviceRequestReference);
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
        return getFeePaymentEntity(paymentStatusCallback.getServiceRequestReference())
            .map(
                feePaymentEntity -> {
                    if (isSecondPayment(paymentStatusCallback, feePaymentEntity)) {
                        log.error(
                            "Fee payment {} is already paid. Current service request is {},"
                                + " recorded payment is {}. Callback service request {} with payment {}"
                                + " is a second payment and needs a refund",
                            feePaymentEntity.getId(),
                            feePaymentEntity.getServiceRequestReference(),
                            feePaymentEntity.getExternalReference(),
                            paymentStatusCallback.getServiceRequestReference(),
                            paymentStatusCallback.getPaymentReference()
                        );
                        return null;
                    }
                    if (isUnpaidCallbackForPaidRow(paymentStatusCallback, feePaymentEntity)) {
                        log.error(
                            "Fee payment {} is already paid."
                                + " Callback for service request {} with status {} was ignored",
                            feePaymentEntity.getId(),
                            paymentStatusCallback.getServiceRequestReference(),
                            paymentStatusCallback.getServiceRequestStatus()
                        );
                        return null;
                    }
                    logOldFeeWhenReplacedBillIsPaid(paymentStatusCallback, feePaymentEntity);
                    feePaymentEntity.setExternalReference(paymentStatusCallback.getPaymentReference());
                    feePaymentEntity
                        .setPaymentStatus(PaymentStatus.fromValue(paymentStatusCallback.getServiceRequestStatus()));

                    SystemEventResult result =
                        callPaymentCallbackHandler(paymentStatusCallback, feePaymentEntity, currentState);

                    feePaymentRepository.save(feePaymentEntity);
                    return result;
                })
            .orElse(null);
    }

    private boolean isSecondPayment(
        PaymentStatusCallback paymentStatusCallback,
        FeePaymentEntity feePaymentEntity
    ) {
        boolean paid = PaymentStatus.PAID.getValue()
            .equalsIgnoreCase(paymentStatusCallback.getServiceRequestStatus());
        return paid
            && feePaymentEntity.getPaymentStatus() == PaymentStatus.PAID
            && !Objects.equals(
                feePaymentEntity.getExternalReference(),
                paymentStatusCallback.getPaymentReference()
            );
    }

    private boolean isUnpaidCallbackForPaidRow(
        PaymentStatusCallback paymentStatusCallback,
        FeePaymentEntity feePaymentEntity
    ) {
        boolean paid = PaymentStatus.PAID.getValue()
            .equalsIgnoreCase(paymentStatusCallback.getServiceRequestStatus());
        return feePaymentEntity.getPaymentStatus() == PaymentStatus.PAID && !paid;
    }

    private void logOldFeeWhenReplacedBillIsPaid(
        PaymentStatusCallback paymentStatusCallback,
        FeePaymentEntity feePaymentEntity
    ) {
        boolean paid = PaymentStatus.PAID.getValue()
            .equalsIgnoreCase(paymentStatusCallback.getServiceRequestStatus());
        boolean notYetPaid = feePaymentEntity.getPaymentStatus() != PaymentStatus.PAID;
        boolean replacedBill = !paymentStatusCallback.getServiceRequestReference()
            .equals(feePaymentEntity.getServiceRequestReference());
        if (paid && notYetPaid && replacedBill) {
            log.info(
                "Fee payment {} was paid against replaced service request {}. The amount paid is the previous fee {}",
                feePaymentEntity.getId(),
                paymentStatusCallback.getServiceRequestReference(),
                feePaymentEntity.getAmount()
            );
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

    private void logUnknownServiceRequest(String serviceRequestReference) {
        log.error(
            "Unable to find a payment with service request reference {}."
                + " It may have been replaced by an earlier re-price",
            serviceRequestReference
        );
    }

    private Optional<FeePaymentEntity> getFeePaymentEntity(String serviceRequestReference) {
        Optional<FeePaymentEntity> optionalFeePaymentEntity = feePaymentRepository
            .findByServiceRequestReferenceForUpdate(serviceRequestReference);

        if (optionalFeePaymentEntity.isEmpty()) {
            logUnknownServiceRequest(serviceRequestReference);
        }

        return optionalFeePaymentEntity;
    }

    private FeePaymentEntity getFeePayment(String serviceRequestReference) {
        return feePaymentRepository.findByServiceRequestReference(serviceRequestReference)
            .orElseThrow(
                () -> new FeePaymentNotFoundException("No fee payment entity found for " + serviceRequestReference)
            );
    }

    private void verifyNotPaidFee(PaymentStatus paymentStatus, String serviceRequestReference) {
        if (paymentStatus == PaymentStatus.PAID || paymentStatus == PaymentStatus.PARTIALLY_PAID) {
            throw new IllegalStateException("Service request " + serviceRequestReference
                                                + " already has a completed status");

        }
    }

}
