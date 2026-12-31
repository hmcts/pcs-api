export const actionMapQuestions: Record<string, string> = {
  "upload a document to the system": "Upload general application",
  "Uploaded file": "Document"
};

export const skipNormalization = new Set([
  'File name',
  'Add an issue date to the file name',
  'Email address (Optional)',
  'Email address',
  '.pdf',
  'Do you know the defendant’s name?',
  'Defendant’s first name',
  'Defendant’s last name',
  'Do you want to use this email address for notifications?',
  'Enter email address',
  'Do you want to tell us anything else that could help with the eviction?',
  'Tell us anything else that could help with the eviction',
  'Message',
  'What does the message relate to?',
  'Reply',
  'Who is the reply for?',
  'Do you need to reply?',
  'Discretionary grounds',
  'Mandatory grounds',
  'Do you know the underlessee or mortgagee’s name?',
  'Is there any other information you want to provide about your reasons for possession?',
  'Do you know the defendant’s name?',
  'Do you know the defendant’s address for service?'
  ]);

export const ignoreAnswerInQuestions = [
  'document',
  'type of document',
  'dogfen',
  'math o ddogfen',
  'defendant’s first name',
  'defendant’s last name',
  'do you know the defendant’s name? ',
  'mandatory grounds (optional)',
  'discretionary grounds (optional)',
  'do you know the defendant’s name?',
  'Is the defendant’s address for service the same as the address of the property you’re claiming possession of?'
];
