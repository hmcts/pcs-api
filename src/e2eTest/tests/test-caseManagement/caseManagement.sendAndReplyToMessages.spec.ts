import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import {initializeExecutor, performValidation} from '@utils/controller';
import test from '@playwright/test';
import { caseInfo } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import {caseSummary, home, user} from '@data/page-data-figma';
import { initializeCMExecutor, performAction } from '@utils/controller-caseManagement';
import {
  checkYourAnswersSendNewMessage, sendAndReplyMessage, sendNewMessage, replyToMessageDetails, replyToMessage
} from "@data/page-data-figma/page-data-caseManagement-figma";
import {getBSTMinutesBetween} from "@utils/common/string.utils";
import { CYAStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { CaseManagementCommonUtils } from '@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action';


test.use({ storageState: undefined })
  test.beforeEach(async ({page, context}) => {
    await context.clearCookies();
    initializeExecutor(page);
    initializeCMExecutor(page);
    await performAction('skipTestIfFlagOff', LD_FLAGS.MAKE_AN_ORDER)
    await test.step(`Given the user creates a case and completes the payment via API,`, async () => {
      await performAction('createCaseAPI', {data: createCaseApiData.createCasePayload});
      await performAction('submitCaseAPI', {data: submitCaseApiData.submitCasePayload()});
      await performAction('getAddressInfo', {data: createCaseApiData.createCasePayload});
      await performAction('updatePaymentAPI');
    });
    await test.step('Given the user navigates to the Manage Cases application', async () => {
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    });
    await test.step('When the user logs in with the appropriate role', async () => {
        await performAction('login', user.hearingCenterAdmin);
    });
    await test.step('Then the user navigates to the case summary page', async () => {
      await performAction('navigateToSummaryPage');
    });
  });

    test.afterEach(async () => {
      if (caseInfo.id) {
        await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
      }
      PageContentValidation.finaliseTest();
    });

    test.describe('Case management - Send and Reply Messages Event to a case @nightly', async () => {
      test('Case management - As a Case Worker successfully Send Messages to Judge user for a case',
        {
          tag: ['@SR, @regression'],
          annotation: [
            {type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7771`},
          ],
        },
        async () => {
          let msg = CaseManagementCommonUtils.generateRandomString(sendNewMessage.messageTextInput as number)
          let sentTimes: string[] = [];
          let repliedTimes: string[] = [];
        await test.step(`Given the user selects the "Send and Reply Messages" event from the event dropdown`, async () => {
            await performAction('selectAnEvent', {eventType: caseSummary.sendAndReplyMessage});
            await performValidation('mainHeader', sendAndReplyMessage.mainHeader);
          });

          await test.step(`And the Case Worker validates the error messages on Send or reply to a message screen`, async () => {
            await performAction('errorValidationSendReplyMessages', sendAndReplyMessage.errorValidation);
          });

          await test.step('When the Case Worker selects the "Send a new message" radio option', async () => {
            await performAction('sendOrReplyMessage', {
              question: sendAndReplyMessage.doYouWantToSendOrReplyQuestion,
              option: sendAndReplyMessage.sendANewMessageRadioOptions,
              nextPage:sendNewMessage.mainHeader
            });
          });

          await test.step('And the Case Worker enters the required details on the Send a New Message screen', async () => {
            await performAction('sendNewMessage', {
              question1: sendNewMessage.messageRelateToQuestion,
              option1: sendNewMessage.applicationCheckBox,
              dropQn: sendNewMessage.whoIsTheMessageForQuestion,
              dropDownOptions: sendNewMessage.messageDropDownOptions[1],
              label1: sendNewMessage.subjectTextLabel,
              input1: sendNewMessage.subjectTextInput,
              question2: sendNewMessage.messageUrgentQuestion,
              option2: sendNewMessage.noRadioOptions,
              label2: sendNewMessage.messageTextLabel,
              input2: msg,
              nextPage:checkYourAnswersSendNewMessage.mainHeader
            });
          });

          const sentStart = new Date();
          await test.step('And the Case Worker saves and continues from the Check Your Answers screen', async () => {
          await performAction('clickButton', checkYourAnswersSendNewMessage.submitButton);
          });

          await test.step('Then the Case Worker confirms that the message has been sent successfully', async () => {
            await performAction('confirmSentMessage');
            await performValidation('bannerAlert', 'Case #.* has been updated with event: Send and reply to messages');
          });
          sentTimes = getBSTMinutesBetween(sentStart);

          await test.step('And the Case Worker verifies that the sent message is displayed in the Open Messages section of the Messages tab', async () => {
            await performAction('clickTab', home.messagesTab);
            await performAction('verifyOpenMessageDetails', {
              messageTitle: sendNewMessage.subjectTextInput,
              from: user.hearingCenterAdmin.userName,
              to: sendNewMessage.messageDropDownOptions[1],
              sentDateTime: sentTimes,
              lastUpdatedDateTime: sentTimes
            });
          });

          CYAStore.getInstance().clearAll();

          await test.step('Given the Judge navigates to the Manage Cases application', async () => {
            await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
          });

          await test.step('And the Judge logs in to the Manage Cases application', async () => {
            await performAction('login', user.judicialJudgeUser);
          });

          await test.step('And the Judge navigates to the case summary page', async () => {
            await performAction('navigateToSummaryPage');
          });

          await test.step('When the Judge selects the "Send and Reply to Messages" event from the event dropdown', async () => {
            await performAction('selectAnEvent', {eventType: caseSummary.sendAndReplyMessage});
            await performValidation('mainHeader', sendAndReplyMessage.mainHeader);
          });

          await test.step('And the Judge selects the "Reply to a message" radio option', async () => {
            await performAction('sendOrReplyMessage', {
              question: sendAndReplyMessage.doYouWantToSendOrReplyQuestion,
              option: sendAndReplyMessage.replyToMessageRadioOptions,
              nextPage:replyToMessage.mainHeader
            });
          });

          await test.step('And the Judge selects the message they want to reply to from the dropdown', async () => {
            await performAction('selectReplyToMessage', {
              dropQn: replyToMessage.whichMessageYouReplyQuestion,
              messageSubject: sendNewMessage.subjectTextInput,
              from: user.hearingCenterAdmin.userName,
              sentDateTime: sentTimes,
              nextPage:replyToMessageDetails.mainHeader
          });
          });

          await test.step('And the Judge enters the required details on the Reply to a Message screen', async () => {
              await performAction('replyToMessageWithDetails', {
                question1: replyToMessageDetails.doYouNeedToReplyQuestion,
                option1: replyToMessageDetails.yesRadioOption,
                question2: replyToMessageDetails.replyUrgentHiddenQuestion,
                option2: replyToMessageDetails.noHiddenRadioOption,
                label: replyToMessageDetails.replyHiddenTextArea,
                input: replyToMessageDetails.replyHiddenTextAreaInput,
                nextPage:checkYourAnswersSendNewMessage.mainHeader
              });
          });

          const replyStart = new Date();
          await test.step('And the Judge saves and continues from the Check Your Answers screen', async () => {
              await performAction('clickButton', checkYourAnswersSendNewMessage.submitButton);
          });

          await test.step('Then the Judge confirms that the reply has been sent successfully', async () => {
            await performAction('confirmReplyMessage');
            await performValidation('bannerAlert', 'Case #.* has been updated with event: Send and reply to messages');
          });
          repliedTimes = getBSTMinutesBetween(replyStart);

          await test.step('And the Judge verifies that the replied message is displayed in the Open Messages section of the Messages tab', async () => {
            await performAction('clickTab', home.messagesTab);
            await performAction('verifyOpenMessageDetails', {
              messageTitle: sendNewMessage.subjectTextInput,
              from: user.hearingCenterAdmin.userName,
              to: sendNewMessage.messageDropDownOptions[1],
              sentDateTime: sentTimes,
              lastUpdatedDateTime: repliedTimes
            });
          });
        });
      });
