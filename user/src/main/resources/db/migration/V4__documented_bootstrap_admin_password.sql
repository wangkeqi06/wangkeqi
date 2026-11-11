-- Replace only the original undocumented bootstrap hash. An administrator who
-- already changed the password keeps the current value.
UPDATE `user`
SET pwd = '$2a$12$BOvcc4iBZyW7mYhcUEtIJOhw/Vsfz9Vmq3TEgDtObnTP99SxX6Kre'
WHERE mail = 'admin@shop.com'
  AND pwd = '$2a$12$CzAWXn965avjRNG37R35TOFUcMnuW05gywsN4VSHf62a1wN0xVRPK';
