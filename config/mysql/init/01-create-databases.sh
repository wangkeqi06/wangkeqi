#!/bin/sh
set -eu

mysql --protocol=socket -uroot <<'SQL'
CREATE DATABASE IF NOT EXISTS shop_user CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shop_product CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shop_order CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shop_payment CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL
