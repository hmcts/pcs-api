const GOVUK = 'https://assets.publishing.service.gov.uk/media';
const FONTS = 'https://raw.githubusercontent.com/google/fonts/d50d12f162efc7bde4ce60f64b03949c56c9f317/ofl/kalam';

export const SOURCES = {
  N5_ENGLAND: {
    file: 'N5_ENGLAND_0526_save.pdf',
    version: '05.26',
    page: 'https://www.gov.uk/government/publications/make-a-claim-for-possession-of-a-property-form-n5',
    url: `${GOVUK}/69e878ba20a498c16734ada4/N5_ENGLAND_0526_save.pdf`,
    sha256: '742959260f075b8959f6a5ea383562e5ab534734509cfb92cda9bff107de0e25',
  },
  N119_ENGLAND: {
    file: 'N119_ENGLAND_0526v3_save.pdf',
    version: '05.26 (v3)',
    page: 'https://www.gov.uk/government/publications/give-details-of-a-claim-for-possession-of-a-rented-residential-property-form-n119',
    url: `${GOVUK}/69fdf82acd2e0e8b5b20b326/N119_ENGLAND_0526v3_save.pdf`,
    sha256: '2f4f2b45804b9fd46804abd8f9d1a72a9e081acb6a749ac6cf0fcf56321a995e',
  },
  N5_WALES: {
    file: 'N5_WALES_0526_save.pdf',
    version: '05.26',
    page: 'https://www.gov.uk/government/publications/make-a-claim-for-possession-of-a-property-form-n5',
    url: `${GOVUK}/69e87a4ced93f72cf81631ff/N5_WALES_0526_save.pdf`,
    sha256: 'e674f9cb63fa437e10ebf6bfbd91112c3059a2ab4c4272c34c7ea09e48667c72',
  },
  N119_WALES: {
    file: 'N119_WALES_1222_save.pdf',
    version: '12.22',
    page: 'https://www.gov.uk/government/publications/give-details-of-a-claim-to-gain-possession-of-a-rented-residential-property-form-n119-wales',
    url: `${GOVUK}/63973728e90e077c2e1ce829/N119_WALES_1222_save.pdf`,
    sha256: '6d4f4741aa05c617a1fcff639b8a583022a7583c48b39f221473b73f6668319b',
  },
  KALAM: {
    file: 'Kalam-Regular.ttf',
    version: 'google/fonts@d50d12f',
    page: 'https://fonts.google.com/specimen/Kalam',
    url: `${FONTS}/Kalam-Regular.ttf`,
    sha256: '57cecb63d4608019371954274ae1d8c397764debd5b19d4a33c1efa4dc923c0b',
    licence: 'SIL Open Font License 1.1 (Copyright (c) 2014, Indian Type Foundry)',
  },
  KALAM_LICENCE: {
    file: 'Kalam-OFL.txt',
    version: 'google/fonts@d50d12f',
    url: `${FONTS}/OFL.txt`,
    sha256: 'f62ef357d3a1c3d27edd35a6e1ba350e8a8d13499797964eeadefbf0b3b15d1f',
  },
};
