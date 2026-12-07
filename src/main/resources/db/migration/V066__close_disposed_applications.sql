-- An application closes when an issued order disposes of it. Close those already disposed of.
UPDATE general_application
SET state = 'GEN_APP_CLOSED'
WHERE state = 'GEN_APP_ISSUED'
  AND id IN (SELECT gen_app_id FROM order_gen_app WHERE decision = 'DISPOSED');
