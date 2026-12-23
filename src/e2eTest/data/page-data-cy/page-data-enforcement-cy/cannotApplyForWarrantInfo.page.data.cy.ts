export const cannotApplyForWarrantInfo = {
  mainHeader: 'Rydych angen caniatâd gan farnwr i wneud cais am y warant i feddiannu',
  permissionExplanationParagraph:
    "Rydych angen caniatâd gan farnwr cyn y gallwch wneud cais am y warant i feddiannu. Mae hyn oherwydd nad yw'r diffynyddion wedi methu â gwneud taliadau sy'n amod dros atal y gorchymyn meddiannu.",
  differentTermHeader: "Os yw'r diffynyddion wedi torri amod gwahanol yn y gorchymyn gohiriedig",
  differentTermParagraph:
    "Os yw'r diffynyddion wedi torri amod gwahanol yn y gorchymyn, rydych yn dal angen caniatâd gan y barnwr. Er enghraifft, os ydynt wedi torri gorchymyn i leihau eu hymddygiad gwrthgymdeithasol.",
  askTheJudgeLink: "Gofynnwch i'r barnwr am ganiatâd i wneud cais am warant i feddiannu (yn agor mewn tab newydd, GOV.UK).",
  previousButton: 'Yn ôl',
  continueButton: 'Parhau',
  cancelLink: 'Canslo',
  errorValidation: 'NO', // set it to 'NO' before raising a PR
  eventCouldNotBeCreatedHeader: 'The event could not be created',
  errorValidationType: { one: 'moneyField', two: 'textField', three: 'radioOptions', four: 'checkBox', five: 'moneyFieldAndRadioOption', six: 'pageLevel' },
  // The page-level error is not translated in the app yet, so it shows in English on the Welsh page
  errorValidationField: {
    errorPageLevel: [
      { type: 'none', input: '', errMessage: 'You cannot continue with this application until you ask the judge for permission to apply for a warrant of possession' },
    ],
},
};