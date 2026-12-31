export const uploadAdditionalDocumentsInformation = (testTitle: string) =>({
  mainHeader: `Uwchlwytho dogfennau ychwanegol`,
  youCanUploadParagraph: testTitle.toLowerCase().includes('claimant')?`Gallwch uwchlwytho dogfen i gefnogi cais, neu i brofi eich bod wedi gwneud rhywbeth.`:`Gallwch uwchlwytho dogfen i gefnogi cais, gwrth-hawliad, neu i ddangos prawf eich bod wedi gwneud rhywbeth.`,
  weUsuallyShareParagraph: testTitle.toLowerCase().includes('claimant')?`Rydym fel arfer yn rhannu unrhyw beth rydych yn ei uwchlwytho gyda'r parti arall, er enghraifft eich tenant neu'r talwr morgais`:`Rydym fel arfer yn rhannu unrhyw beth rydych yn ei uwchlwytho gyda'r partïon eraill, er enghraifft diffynyddion eraill, landlord, cymdeithas dai neu ddarparwr morgais y diffynnydd.`,
  ifYourApplicationParagraph: `Os yw eich cais yn un 'heb rybudd' (ble rydych wedi gofyn i ni ystyried eich cais heb ddweud wrth y parti arall) ni fyddwn yn rhannu unrhyw beth gyda nhw.`,
  whatYouCanUploadParagraph: `Beth gallwch ei uwchlwytho`,
  youCanUploadAnyDocsParagraph: `Gallwch uwchlwytho unrhyw ddogfennau rydych chi'n meddwl sy'n berthnasol.`,
  forExampleYouCanShareParagraph: `Er enghraifft, gallwch rannu:`,
  proofOfEvictionList:testTitle.toLowerCase().includes('claimant')?`prawf eich bod wedi canslo troi allan`:``,
  evidenceThatJudgeList: testTitle.toLowerCase().includes('claimant')?`tystiolaeth y mae barnwr wedi gofyn amdani, fel datganiad tyst, neu gytundeb tenantiaeth`:`tystiolaeth y mae barnwr wedi gofyn amdani, fel cyfriflenni banc yn dangos eich taliadau rhent`,
  photographsOfPropertyList: testTitle.toLowerCase().includes('claimant')?`ffotograffau o ddifrod i'r eiddo`:`lluniau o'r eiddo mewn cyflwr gwael, fel lleithder yn yr ystafell ymolchi`,
  reportFromElectricianList: testTitle.toLowerCase().includes('claimant')?`archwiliad o'r eiddo, neu adroddiad gan syrfëwr`:`adroddiad gan drydanwr neu blymwr, yn dangos tystiolaeth o waith trwsio sydd angen ei wneud`,
  emailsOrLettersList: testTitle.toLowerCase().includes('claimant')?`llythyrau, e-byst a negeseuon testun gan y diffynnydd`:`negeseuon e-bost neu lythyrau gan yr hawlydd (landlord, cymdeithas dai neu fenthycwr morgeisi y diffynnydd)`,
  youCanUploadFollowingParagraph: `Gallwch uwchlwytho'r mathau canlynol o ffeiliau:`,
  docWordList: `DOC/DOCX(Word)`, // Displayed in English in AAT
  xlsExcelList: `XLS/XLSX(Excel)`, // Displayed in English in AAT
  pptPowerPointList: `PPT/PPTX(PowerPoint)`, // Displayed in English in AAT
  pdfList: `PDF`, // Displayed in English in AAT
  rtfList: `RTF`, // Displayed in English in AAT
  txtList: `TXT`, // Displayed in English in AAT
  csvList: `CSV`, // Displayed in English in AAT
  jpgList: `JPG/JPEG`, // Displayed in English in AAT
  pngList: `PNG`, // Displayed in English in AAT
  bmpList: `BMP`, // Displayed in English in AAT
  tifList: `TIF/TIFF`, // Displayed in English in AAT
  youCannotUploadParagraph: `Ni allwch uwchlwytho ffeiliau sain neu fideo.`,
  continueButton: `Parhau`,
  previousButton: `Yn ôl`,
  cymraegLink: `English`,
  cancelLink: `Canslo`,
  feedbackLink: `adborth`,
});
