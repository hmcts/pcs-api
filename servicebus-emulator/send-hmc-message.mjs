// Sends an HMC hearing notification to the local Service Bus emulator, as HMC would.
// Usage: node send-hmc-message.mjs <caseRef> [hearingId] [hmcStatus] [listingStatus] [deploymentId]
import { randomUUID } from 'node:crypto';
import { ServiceBusClient } from '@azure/service-bus';

const [caseRef, hearingId = '2000000123', hmcStatus = 'LISTED', listingStatus = 'FIXED', deploymentId] = process.argv.slice(2);
if (!caseRef) {
  console.error('Usage: node send-hmc-message.mjs <caseRef> [hearingId] [hmcStatus] [listingStatus] [deploymentId]');
  process.exit(1);
}

const connectionString = process.env.HEARINGS_SERVICEBUS_CONNECTION_STRING
  ?? 'Endpoint=sb://localhost;SharedAccessKeyName=RootManageSharedAccessKey;SharedAccessKey=SAS_KEY_VALUE;'
    + 'UseDevelopmentEmulator=true;';
const topic = process.env.HEARINGS_SERVICEBUS_TOPIC ?? 'hmc-to-cft-aat';

const message = {
  messageId: randomUUID(),
  contentType: 'application/json',
  body: {
    hmctsServiceCode: 'AAA3',
    caseRef,
    hearingID: hearingId,
    hearingUpdate: {
      HMCStatus: hmcStatus,
      hearingListingStatus: listingStatus,
      nextHearingDate: '2027-01-11T10:00:00',
      hearingVenueId: '231596',
    },
  },
  applicationProperties: {
    hmctsServiceId: 'AAA3',
    ...(deploymentId ? { hmctsDeploymentId: deploymentId } : {}),
  },
};

const client = new ServiceBusClient(connectionString);
try {
  await client.createSender(topic).sendMessages(message);
  console.log(`Sent message ${message.messageId} to ${topic}:`, JSON.stringify(message.body));
} finally {
  await client.close();
}
