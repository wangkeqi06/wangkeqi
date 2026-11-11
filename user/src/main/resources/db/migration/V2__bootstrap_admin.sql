INSERT INTO user (name, pwd, head_img, slogan, sex, points, role, create_time, mail, secret)
SELECT '管理员',
       '$2a$12$CzAWXn965avjRNG37R35TOFUcMnuW05gywsN4VSHf62a1wN0xVRPK',
       NULL, NULL, NULL, 0, 1, NOW(), 'admin@shop.com', NULL
WHERE NOT EXISTS (SELECT 1 FROM user WHERE mail = 'admin@shop.com');
