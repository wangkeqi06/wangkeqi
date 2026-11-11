START TRANSACTION;

INSERT INTO product_category (id, parent_id, name, level, sort, status, create_time, update_time) VALUES
  (18, 0,  '服饰鞋包',       1, 5, 1, NOW(), NOW()),
  (19, 0,  '美妆个护',       1, 6, 1, NOW(), NOW()),
  (20, 0,  '食品饮料',       1, 7, 1, NOW(), NOW()),
  (21, 0,  '母婴玩具宠物',   1, 8, 1, NOW(), NOW()),
  (22, 18, '服装',           2, 1, 1, NOW(), NOW()),
  (23, 18, '鞋靴',           2, 2, 1, NOW(), NOW()),
  (24, 18, '箱包',           2, 3, 1, NOW(), NOW()),
  (25, 19, '护肤彩妆',       2, 1, 1, NOW(), NOW()),
  (26, 19, '个人护理',       2, 2, 1, NOW(), NOW()),
  (27, 20, '零食饮品',       2, 1, 1, NOW(), NOW()),
  (28, 20, '粮油冲饮',       2, 2, 1, NOW(), NOW()),
  (29, 21, '母婴用品',       2, 1, 1, NOW(), NOW()),
  (30, 21, '玩具模型',       2, 2, 1, NOW(), NOW()),
  (31, 21, '宠物用品',       2, 3, 1, NOW(), NOW()),
  (32, 16, '家具软装',       2, 3, 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE
  parent_id = VALUES(parent_id),
  name = VALUES(name),
  level = VALUES(level),
  sort = VALUES(sort),
  status = 1,
  update_time = NOW();

UPDATE product SET category_id = 3, name = 'Apple iPhone 16 Pro 256GB',
  subtitle = 'A18 Pro 芯片 · 原色钛金属 · 4800 万像素主摄',
  main_img = '/assets/products/real/iphone16pro.jpg', images = '[]',
  detail = '<p><strong>Apple iPhone 16 Pro</strong></p><p>6.3 英寸超视网膜 XDR 显示屏，A18 Pro 芯片，支持 4K 杜比视界视频拍摄。演示价格仅供参考，请以品牌官方售价为准。</p>',
  price = 7999.00, original_price = 8999.00, stock = 70, sales = 286, status = 1, update_time = NOW()
WHERE id = 1;

UPDATE product SET category_id = 4, name = 'ASUS ROG 枪神8 Plus',
  subtitle = 'i9-14900HX · RTX 4060 · 16GB+1TB',
  main_img = '/assets/products/real/rog-strix-g16.jpg', images = '[]',
  detail = '<p><strong>ROG 枪神8 Plus 游戏本</strong></p><p>高性能处理器与独立显卡组合，高刷新率电竞屏适合大型游戏和内容创作。演示价格仅供参考。</p>',
  price = 11999.00, original_price = 13999.00, stock = 30, sales = 91, status = 1, update_time = NOW()
WHERE id = 2;

UPDATE product SET category_id = 5, name = 'Apple AirPods Pro 2',
  subtitle = '主动降噪 · 自适应通透 · USB-C 充电盒',
  main_img = '/assets/products/real/airpods-pro-2.jpg', images = '[]',
  detail = '<p><strong>Apple AirPods Pro 第二代</strong></p><p>主动降噪、自适应通透模式和个性化空间音频，适合通勤与日常佩戴。</p>',
  price = 1899.00, original_price = 1999.00, stock = 80, sales = 518, status = 1, update_time = NOW()
WHERE id = 3;

UPDATE product SET category_id = 6, name = 'HUAWEI WATCH GT 5 Pro',
  subtitle = '钛金属表壳 · 专业健康监测 · 长续航',
  main_img = '/assets/products/real/huawei-watch-gt5-pro.jpg', images = '[]',
  detail = '<p><strong>HUAWEI WATCH GT 5 Pro</strong></p><p>支持心率、血氧、睡眠与多种运动模式监测，兼顾商务和运动佩戴。</p>',
  price = 2488.00, original_price = 2988.00, stock = 50, sales = 163, status = 1, update_time = NOW()
WHERE id = 4;

UPDATE product SET category_id = 7, name = 'Logitech MX Mechanical 无线机械键盘',
  subtitle = '矮轴机械结构 · 三模连接 · 智能背光',
  main_img = '/assets/products/real/logitech-mx-mechanical.jpg', images = '[]',
  detail = '<p><strong>罗技 MX Mechanical</strong></p><p>适合多设备办公的无线机械键盘，支持蓝牙和接收器连接，并具备智能背光。</p>',
  price = 899.00, original_price = 999.00, stock = 90, sales = 132, status = 1, update_time = NOW()
WHERE id = 5;

UPDATE product SET category_id = 7, name = 'Dell UltraSharp U2723QE 显示器',
  subtitle = '27 英寸 4K IPS Black · Type-C · 升降旋转',
  main_img = '/assets/products/real/dell-u2723qe.jpg', images = '[]',
  detail = '<p><strong>戴尔 UltraSharp 27 英寸 4K 显示器</strong></p><p>IPS Black 面板、丰富接口和人体工学支架，适合专业办公与内容创作。</p>',
  price = 3999.00, original_price = 4499.00, stock = 40, sales = 84, status = 1, update_time = NOW()
WHERE id = 6;

UPDATE product SET category_id = 8, name = 'Apple iPad Air 11 英寸 M2',
  subtitle = 'M2 芯片 · 11 英寸全面屏 · 128GB',
  main_img = '/assets/products/real/ipad-air-m2.jpg', images = '[]',
  detail = '<p><strong>Apple iPad Air M2</strong></p><p>轻薄全面屏设计，支持 Apple Pencil Pro 和妙控键盘，适合学习、办公和影音娱乐。</p>',
  price = 4799.00, original_price = 5199.00, stock = 65, sales = 205, status = 1, update_time = NOW()
WHERE id = 7;

UPDATE product SET category_id = 9, name = 'Sony Alpha 7C II 全画幅相机',
  subtitle = '3300 万像素 · 4K 视频 · 轻量全画幅',
  main_img = '/assets/products/real/sony-a7c-ii.jpg', images = '[]',
  detail = '<p><strong>索尼 Alpha 7C II</strong></p><p>紧凑轻量的全画幅微单相机，具备快速对焦和高质量视频能力，适合旅行与人像创作。</p>',
  price = 13999.00, original_price = 14999.00, stock = 25, sales = 46, status = 1, update_time = NOW()
WHERE id = 8;

UPDATE product SET category_id = 5, name = 'JBL Flip 7 便携蓝牙音箱',
  subtitle = 'IP68 防水 · 强劲低音 · 多台串联',
  main_img = '/assets/products/real/jbl-flip-7.jpg', images = '[]',
  detail = '<p><strong>JBL Flip 7</strong></p><p>适合居家、露营和户外聚会的便携蓝牙音箱，支持防水和多台音箱串联。</p>',
  price = 999.00, original_price = 1199.00, stock = 80, sales = 318, status = 1, update_time = NOW()
WHERE id = 9;

UPDATE product SET category_id = 5, name = 'Sony WH-1000XM5 头戴式降噪耳机',
  subtitle = '旗舰降噪 · 30 小时续航 · 多点连接',
  main_img = '/assets/products/real/sony-wh1000xm5.jpg', images = '[]',
  detail = '<p><strong>索尼 WH-1000XM5</strong></p><p>旗舰级主动降噪耳机，支持多点连接和高解析音频，适合通勤与长时间办公。</p>',
  price = 2899.00, original_price = 3199.00, stock = 60, sales = 244, status = 1, update_time = NOW()
WHERE id = 10;

UPDATE product SET category_id = 10, name = 'Logitech MX Master 3S 无线鼠标',
  subtitle = '8000 DPI · 静音按键 · 多设备切换',
  main_img = '/assets/products/real/logitech-mx-master-3s.jpg', images = '[]',
  detail = '<p><strong>罗技 MX Master 3S</strong></p><p>人体工学无线鼠标，支持多设备切换、高速滚动和静音按键。</p>',
  price = 699.00, original_price = 799.00, stock = 120, sales = 690, status = 1, update_time = NOW()
WHERE id = 11;

UPDATE product SET category_id = 11, name = 'TP-LINK BE6500 Wi-Fi 7 路由器',
  subtitle = 'Wi-Fi 7 双频 · 2.5G 网口 · 全屋覆盖',
  main_img = '/assets/products/real/tplink-be6500.jpg', images = '[]',
  detail = '<p><strong>TP-LINK BE6500 Wi-Fi 7 路由器</strong></p><p>面向多设备家庭和高速宽带的 Wi-Fi 7 路由器，支持 2.5G 网口和 EasyMesh 组网。</p>',
  price = 599.00, original_price = 699.00, stock = 95, sales = 372, status = 1, update_time = NOW()
WHERE id = 12;

UPDATE product SET category_id = 32, name = 'Knoll Saarinen 会议椅',
  subtitle = '经典郁金香造型 · 人体工学 · 家用办公',
  main_img = '/assets/products/real/knoll-chair.webp', images = '[]',
  detail = '<p><strong>Knoll Saarinen 会议椅</strong></p><p>经典现代家具设计，适合书房、会议区和居家办公空间。</p>',
  price = 4999.00, original_price = 5999.00, stock = 20, sales = 27, status = 1, update_time = NOW()
WHERE id = 13;

UPDATE product SET category_id = 13, name = 'DeLonghi Magnifica Start 全自动咖啡机',
  subtitle = '研磨萃取一体 · 奶泡系统 · 一键咖啡',
  main_img = '/assets/products/real/delonghi-magnifica-start.jpg', images = '[]',
  detail = '<p><strong>德龙 Magnifica Start 全自动咖啡机</strong></p><p>内置研磨器和奶泡系统，方便在家制作意式浓缩、拿铁和美式咖啡。</p>',
  price = 4499.00, original_price = 4999.00, stock = 45, sales = 62, status = 1, update_time = NOW()
WHERE id = 14;

UPDATE product SET category_id = 13, name = 'Starbucks 经典陶瓷咖啡杯',
  subtitle = '咖啡门店同款风格 · 陶瓷杯身 · 家用办公',
  main_img = '/assets/products/real/starbucks-mug.jpg', images = '[]',
  detail = '<p><strong>星巴克经典陶瓷咖啡杯</strong></p><p>适合家庭和办公室使用的陶瓷咖啡杯，日常咖啡与茶饮均适用。</p>',
  price = 139.00, original_price = 199.00, stock = 200, sales = 840, status = 1, update_time = NOW()
WHERE id = 15;

UPDATE product SET category_id = 15, name = 'Osprey Daylite Plus 日光双肩包',
  subtitle = '20L 容量 · 透气背负 · 城市户外两用',
  main_img = '/assets/products/real/osprey-daylite-plus.jpg', images = '[]',
  detail = '<p><strong>Osprey Daylite Plus 日光双肩包</strong></p><p>轻量多用途双肩包，可用于通勤、徒步和短途旅行，带独立电脑仓。</p>',
  price = 699.00, original_price = 799.00, stock = 70, sales = 175, status = 1, update_time = NOW()
WHERE id = 16;

UPDATE product SET category_id = 14, name = 'Decathlon 可调节哑铃 20kg',
  subtitle = '快速调节 · 防滑握把 · 家用力量训练',
  main_img = '/assets/products/real/decathlon-dumbbell.jpg', images = '[]',
  detail = '<p><strong>迪卡侬可调节哑铃 20kg</strong></p><p>适合居家力量训练的可调节哑铃，节省空间并覆盖多种训练重量。</p>',
  price = 399.00, original_price = 499.00, stock = 50, sales = 93, status = 1, update_time = NOW()
WHERE id = 17;

UPDATE product SET category_id = 15, name = 'Ray-Ban RB2140 偏光太阳镜',
  subtitle = '经典 Wayfarer 镜框 · 偏光镜片 · UV400',
  main_img = '/assets/products/real/rayban-rb2140.jpg', images = '[]',
  detail = '<p><strong>Ray-Ban RB2140 经典太阳镜</strong></p><p>经典复古镜框与偏光镜片组合，适合驾驶、旅行和日常户外使用。</p>',
  price = 1290.00, original_price = 1490.00, stock = 80, sales = 210, status = 1, update_time = NOW()
WHERE id = 18;

INSERT INTO product (id, category_id, name, subtitle, main_img, images, detail, price, original_price, stock, sales, status, create_time, update_time) VALUES
(19, 3, 'HUAWEI Mate 70 Pro 12GB+512GB', '红枫原色影像 · 鸿蒙智能 · 卫星通信', '/assets/products/real/huawei-mate70-pro.jpg', '[]', '<p><strong>华为 Mate 70 Pro</strong></p><p>高端旗舰手机，兼顾影像、通信和日常性能。演示价格仅供参考。</p>', 6499.00, 6999.00, 55, 330, 1, NOW(), NOW()),
(20, 3, 'Xiaomi 15 12GB+256GB', '徕卡影像 · 骁龙旗舰平台 · 小尺寸旗舰', '/assets/products/real/xiaomi-15.jpg', '[]', '<p><strong>小米 15</strong></p><p>小巧机身与旗舰性能兼备，配备徕卡影像系统。演示价格仅供参考。</p>', 4499.00, 4999.00, 75, 410, 1, NOW(), NOW()),
(21, 4, 'Lenovo 拯救者 Y9000P 2025', 'i9-14900HX · RTX 4060 · 2.5K 高刷屏', '/assets/products/real/lenovo-legion-y9000p.jpg', '[]', '<p><strong>联想拯救者 Y9000P</strong></p><p>面向游戏玩家和专业创作人群的高性能游戏本。</p>', 10499.00, 11999.00, 35, 66, 1, NOW(), NOW()),
(22, 4, 'Apple MacBook Air 13 英寸 M4', 'M4 芯片 · 16GB+512GB · 轻薄长续航', '/assets/products/real/macbook-air-m4.jpg', '[]', '<p><strong>Apple MacBook Air M4</strong></p><p>轻薄无风扇设计，适合办公、学习和移动创作。</p>', 9499.00, 10999.00, 40, 123, 1, NOW(), NOW()),
(23, 24, 'Louis Vuitton Neverfull MM 手袋', '经典托特包型 · 大容量 · 通勤旅行两用', '/assets/products/real/louis-vuitton-neverfull.jpg', '[]', '<p><strong>路易威登 Neverfull MM</strong></p><p>经典大容量托特手袋，兼顾日常通勤和短途旅行。</p>', 16000.00, 17500.00, 12, 18, 1, NOW(), NOW()),
(24, 24, 'Balenciaga Le City Small 手袋', '做旧皮革 · 机车包轮廓 · 可拆卸肩带', '/assets/products/real/balenciaga-le-city.jpg', '[]', '<p><strong>巴黎世家 Le City Small</strong></p><p>经典机车包设计，具有鲜明轮廓和日常实用容量。</p>', 23500.00, 24900.00, 8, 9, 1, NOW(), NOW()),
(25, 23, 'Nike Air Force 1 经典小白鞋', '经典篮球鞋轮廓 · 皮革鞋面 · 日常百搭', '/assets/products/real/nike-air-force-1.jpg', '[]', '<p><strong>Nike Air Force 1</strong></p><p>经典百搭运动鞋，适合日常通勤和休闲穿搭。</p>', 799.00, 899.00, 120, 780, 1, NOW(), NOW()),
(26, 23, 'adidas Samba OG 复古德训鞋', '经典 T 头设计 · 麂皮细节 · 复古百搭', '/assets/products/real/adidas-samba-og.jpg', '[]', '<p><strong>adidas Samba OG</strong></p><p>经典复古鞋型，适合日常休闲、街头和轻运动穿搭。</p>', 799.00, 899.00, 100, 620, 1, NOW(), NOW()),
(27, 22, 'lululemon Align 高腰瑜伽裤 25 英寸', '轻盈裸感面料 · 高腰设计 · 日常运动', '/assets/products/real/lululemon-align.jpg', '[]', '<p><strong>lululemon Align 高腰瑜伽裤</strong></p><p>柔软轻盈的运动紧身裤，适合瑜伽、普拉提和日常穿搭。</p>', 850.00, 980.00, 70, 230, 1, NOW(), NOW()),
(28, 22, 'UNIQLO U 纯棉圆领 T 恤', '厚实棉质 · 宽松剪裁 · 四季基础款', '/assets/products/real/uniqlo-u-tshirt.jpg', '[]', '<p><strong>优衣库 U 系列纯棉 T 恤</strong></p><p>适合日常叠穿的经典基础款，剪裁简洁舒适。</p>', 99.00, 129.00, 300, 1500, 1, NOW(), NOW()),
(29, 25, 'Lancôme 小黑瓶精华 50ml', '二裂酵母精华 · 修护屏障 · 日常护肤', '/assets/products/real/lancome-genifique.jpg', '[]', '<p><strong>兰蔻小黑瓶精华</strong></p><p>日常修护精华，适合作为洁面后的护肤步骤。</p>', 1080.00, 1280.00, 85, 95, 1, NOW(), NOW()),
(30, 25, 'Estée Lauder 小棕瓶精华 50ml', '夜间修护 · 保湿维稳 · 经典精华', '/assets/products/real/estee-lauder-anr.jpg', '[]', '<p><strong>雅诗兰黛小棕瓶精华</strong></p><p>经典夜间修护精华，适合日常保湿与维稳护理。</p>', 1050.00, 1250.00, 75, 82, 1, NOW(), NOW()),
(31, 25, 'YSL 小金条口红', '高显色质地 · 丝绒妆效 · 日常通勤', '/assets/products/real/ysl-rouge-pur-couture.jpg', '[]', '<p><strong>圣罗兰小金条口红</strong></p><p>高显色唇膏，适合日常通勤与正式场合妆容。</p>', 390.00, 450.00, 150, 360, 1, NOW(), NOW()),
(32, 26, 'Dyson Supersonic HD15 吹风机', '高速数码马达 · 智能控温 · 多风嘴', '/assets/products/real/dyson-supersonic.jpg', '[]', '<p><strong>戴森 Supersonic HD15 吹风机</strong></p><p>高速气流快速干发，配备多款磁吸风嘴满足不同造型需求。</p>', 3399.00, 3699.00, 50, 71, 1, NOW(), NOW()),
(33, 28, 'Starbucks House Blend 咖啡豆 1.13kg', '中度烘焙 · 可可坚果风味 · 整豆咖啡', '/assets/products/real/starbucks-house-blend.jpg', '[]', '<p><strong>星巴克 House Blend 咖啡豆</strong></p><p>中度烘焙整豆咖啡，适合意式咖啡机和手冲制作。</p>', 268.00, 328.00, 120, 208, 1, NOW(), NOW()),
(34, 27, 'Coca-Cola Zero 零糖可乐 330ml×24', '零糖零卡 · 经典气泡口感 · 家庭分享装', '/assets/products/real/coca-cola-zero.jpg', '[]', '<p><strong>可口可乐零糖家庭装</strong></p><p>24 罐家庭分享装，适合聚会、餐饮和日常饮用。</p>', 69.90, 89.90, 200, 960, 1, NOW(), NOW()),
(35, 32, 'IKEA POÄNG 波昂扶手椅', '曲木框架 · 高回弹坐垫 · 北欧家居', '/assets/products/real/ikea-poang.jpg', '[]', '<p><strong>宜家 POÄNG 波昂扶手椅</strong></p><p>经典北欧家具设计，适合客厅、书房和阅读角。</p>', 799.00, 999.00, 65, 148, 1, NOW(), NOW()),
(36, 12, 'Haier 501L 十字对开门冰箱', '一级能效 · 干湿分储 · 大容量家用', '/assets/products/real/haier-refrigerator.jpg', '[]', '<p><strong>海尔 501L 十字对开门冰箱</strong></p><p>大容量家庭冰箱，具备干湿分储和多循环送风功能。</p>', 4999.00, 5799.00, 28, 58, 1, NOW(), NOW()),
(37, 12, 'Dyson 360 Vis Nav 扫地机器人', '智能路径规划 · 强吸力 · 自动集尘拓展', '/assets/products/real/dyson-v12.jpg', '[]', '<p><strong>戴森 360 Vis Nav 扫地机器人</strong></p><p>智能规划清扫路径，适合家庭硬地板和地毯日常清洁。</p>', 5999.00, 6499.00, 30, 42, 1, NOW(), NOW()),
(38, 30, 'LEGO City 60130 城市警察岛', '754 颗粒 · 6-12 岁 · 城市冒险积木', '/assets/products/real/lego-technic-ferrari.jpg', '[]', '<p><strong>乐高城市系列 60130</strong></p><p>包含警察岛、快艇和直升机等模型的积木套装，适合亲子拼搭。</p>', 1299.00, 1599.00, 45, 69, 1, NOW(), NOW()),
(39, 29, 'Pampers 一级帮纸尿裤 M54', '柔软透气 · 快速吸收 · 日常婴儿护理', '/assets/products/real/pampers-diapers.jpg', '[]', '<p><strong>帮宝适一级帮纸尿裤</strong></p><p>柔软透气材质，适合婴儿日常护理和夜间使用。</p>', 189.00, 239.00, 200, 420, 1, NOW(), NOW()),
(40, 31, 'Royal Canin 皇家成年猫粮 2kg', '均衡营养 · 成猫日常主粮 · 易消化配方', '/assets/products/real/royal-canin-cat-food.webp', '[]', '<p><strong>皇家成年猫主粮</strong></p><p>适合成年猫日常营养需求的主粮，具体喂食量请参考包装说明。</p>', 259.00, 329.00, 100, 330, 1, NOW(), NOW());

UPDATE product_sku SET sku_code = 'IP16PRO-256-BLACK',
  specs = JSON_OBJECT('颜色', '黑色钛金属', '存储', '256GB'),
  price = 7999.00, stock = 40, img = '/assets/products/real/iphone16pro.jpg', update_time = NOW()
WHERE id = 1;
UPDATE product_sku SET sku_code = 'IP16PRO-512-DESERT',
  specs = JSON_OBJECT('颜色', '沙漠色钛金属', '存储', '512GB'),
  price = 8999.00, stock = 30, img = '/assets/products/real/iphone16pro.jpg', update_time = NOW()
WHERE id = 2;
UPDATE product_sku SET sku_code = 'ROG-G16-RTX4060',
  specs = JSON_OBJECT('显卡', 'RTX 4060', '内存', '16GB', '硬盘', '1TB'),
  price = 11999.00, stock = 20, img = '/assets/products/real/rog-strix-g16.jpg', update_time = NOW()
WHERE id = 3;
UPDATE product_sku SET sku_code = 'ROG-G16-RTX4070',
  specs = JSON_OBJECT('显卡', 'RTX 4070', '内存', '32GB', '硬盘', '1TB'),
  price = 13999.00, stock = 10, img = '/assets/products/real/rog-strix-g16.jpg', update_time = NOW()
WHERE id = 4;

UPDATE product_sku SET sku_code = 'AIRPODS-PRO-2', specs = JSON_OBJECT('接口', 'USB-C', '版本', '第二代'), price = 1899.00, stock = 80, img = '/assets/products/real/airpods-pro-2.jpg' WHERE id = 5;
UPDATE product_sku SET sku_code = 'HUAWEI-GT5-PRO-46', specs = JSON_OBJECT('表壳', '钛金属', '尺寸', '46mm'), price = 2488.00, stock = 50, img = '/assets/products/real/huawei-watch-gt5-pro.jpg' WHERE id = 6;
UPDATE product_sku SET sku_code = 'LOGITECH-MX-MECH', specs = JSON_OBJECT('轴体', '矮轴机械', '连接', '三模'), price = 899.00, stock = 90, img = '/assets/products/real/logitech-mx-mechanical.jpg' WHERE id = 7;
UPDATE product_sku SET sku_code = 'DELL-U2723QE', specs = JSON_OBJECT('尺寸', '27英寸', '分辨率', '4K'), price = 3999.00, stock = 40, img = '/assets/products/real/dell-u2723qe.jpg' WHERE id = 8;
UPDATE product_sku SET sku_code = 'IPAD-AIR-M2-128', specs = JSON_OBJECT('芯片', 'M2', '存储', '128GB'), price = 4799.00, stock = 65, img = '/assets/products/real/ipad-air-m2.jpg' WHERE id = 9;
UPDATE product_sku SET sku_code = 'SONY-A7C-II-BODY', specs = JSON_OBJECT('套装', '单机身', '传感器', '全画幅'), price = 13999.00, stock = 25, img = '/assets/products/real/sony-a7c-ii.jpg' WHERE id = 10;
UPDATE product_sku SET sku_code = 'JBL-FLIP7-BLACK', specs = JSON_OBJECT('颜色', '黑色', '防护', 'IP68'), price = 999.00, stock = 80, img = '/assets/products/real/jbl-flip-7.jpg' WHERE id = 11;
UPDATE product_sku SET sku_code = 'SONY-XM5-BLACK', specs = JSON_OBJECT('颜色', '黑色', '连接', '蓝牙多点'), price = 2899.00, stock = 60, img = '/assets/products/real/sony-wh1000xm5.jpg' WHERE id = 12;
UPDATE product_sku SET sku_code = 'MX-MASTER-3S-GRAPHITE', specs = JSON_OBJECT('颜色', '石墨黑', '连接', '蓝牙/USB接收器'), price = 699.00, stock = 120, img = '/assets/products/real/logitech-mx-master-3s.jpg' WHERE id = 13;
UPDATE product_sku SET sku_code = 'TPLINK-BE6500', specs = JSON_OBJECT('协议', 'Wi-Fi 7', '网口', '2.5G'), price = 599.00, stock = 95, img = '/assets/products/real/tplink-be6500.jpg' WHERE id = 14;
UPDATE product_sku SET sku_code = 'KNOLL-SAARINEN-RED', specs = JSON_OBJECT('颜色', '红色', '类型', '会议椅'), price = 4999.00, stock = 20, img = '/assets/products/real/knoll-chair.webp' WHERE id = 15;
UPDATE product_sku SET sku_code = 'DELONGHI-START', specs = JSON_OBJECT('类型', '全自动咖啡机', '奶泡', '支持'), price = 4499.00, stock = 45, img = '/assets/products/real/delonghi-magnifica-start.jpg' WHERE id = 16;
UPDATE product_sku SET sku_code = 'STARBUCKS-MUG', specs = JSON_OBJECT('材质', '陶瓷', '容量', '约350ml'), price = 139.00, stock = 200, img = '/assets/products/real/starbucks-mug.jpg' WHERE id = 17;
UPDATE product_sku SET sku_code = 'OSPREY-DAYLITE-PLUS', specs = JSON_OBJECT('容量', '20L', '颜色', '深蓝'), price = 699.00, stock = 70, img = '/assets/products/real/osprey-daylite-plus.jpg' WHERE id = 18;
UPDATE product_sku SET sku_code = 'DECATHLON-DUMBBELL-20', specs = JSON_OBJECT('重量', '20kg', '类型', '可调节'), price = 399.00, stock = 50, img = '/assets/products/real/decathlon-dumbbell.jpg' WHERE id = 19;
UPDATE product_sku SET sku_code = 'RAYBAN-RB2140', specs = JSON_OBJECT('镜框', '黑色', '镜片', '偏光'), price = 1290.00, stock = 80, img = '/assets/products/real/rayban-rb2140.jpg' WHERE id = 20;

INSERT INTO product_sku (product_id, sku_code, specs, price, stock, sales, img, create_time, update_time) VALUES
(19, 'HUAWEI-MATE70PRO-512', JSON_OBJECT('内存', '12GB', '存储', '512GB'), 6499.00, 55, 0, '/assets/products/real/huawei-mate70-pro.jpg', NOW(), NOW()),
(20, 'XIAOMI15-256', JSON_OBJECT('内存', '12GB', '存储', '256GB'), 4499.00, 75, 0, '/assets/products/real/xiaomi-15.jpg', NOW(), NOW()),
(21, 'LEGION-Y9000P-2025', JSON_OBJECT('显卡', 'RTX 4060', '内存', '16GB'), 10499.00, 35, 0, '/assets/products/real/lenovo-legion-y9000p.jpg', NOW(), NOW()),
(22, 'MACBOOK-AIR-M4-512', JSON_OBJECT('芯片', 'M4', '存储', '512GB'), 9499.00, 40, 0, '/assets/products/real/macbook-air-m4.jpg', NOW(), NOW()),
(23, 'LV-NEVERFULL-MM', JSON_OBJECT('尺寸', 'MM', '材质', '经典帆布'), 16000.00, 12, 0, '/assets/products/real/louis-vuitton-neverfull.jpg', NOW(), NOW()),
(24, 'BALENCIAGA-LE-CITY-S', JSON_OBJECT('尺寸', 'Small', '颜色', '黑色'), 23500.00, 8, 0, '/assets/products/real/balenciaga-le-city.jpg', NOW(), NOW()),
(25, 'NIKE-AF1-WHITE', JSON_OBJECT('颜色', '白色', '尺码', '42'), 799.00, 120, 0, '/assets/products/real/nike-air-force-1.jpg', NOW(), NOW()),
(26, 'ADIDAS-SAMBA-OG', JSON_OBJECT('颜色', '黑白', '尺码', '42'), 799.00, 100, 0, '/assets/products/real/adidas-samba-og.jpg', NOW(), NOW()),
(27, 'LULULEMON-ALIGN-25', JSON_OBJECT('长度', '25英寸', '尺码', 'M'), 850.00, 70, 0, '/assets/products/real/lululemon-align.jpg', NOW(), NOW()),
(28, 'UNIQLO-U-TEE-WHITE', JSON_OBJECT('颜色', '白色', '尺码', 'M'), 99.00, 300, 0, '/assets/products/real/uniqlo-u-tshirt.jpg', NOW(), NOW()),
(29, 'LANCOME-GENIFIQUE-50', JSON_OBJECT('容量', '50ml', '类型', '精华'), 1080.00, 85, 0, '/assets/products/real/lancome-genifique.jpg', NOW(), NOW()),
(30, 'ESTEE-ANR-50', JSON_OBJECT('容量', '50ml', '类型', '精华'), 1050.00, 75, 0, '/assets/products/real/estee-lauder-anr.jpg', NOW(), NOW()),
(31, 'YSL-LIPSTICK', JSON_OBJECT('色号', '1966', '质地', '丝绒'), 390.00, 150, 0, '/assets/products/real/ysl-rouge-pur-couture.jpg', NOW(), NOW()),
(32, 'DYSON-HD15', JSON_OBJECT('型号', 'HD15', '颜色', '紫红'), 3399.00, 50, 0, '/assets/products/real/dyson-supersonic.jpg', NOW(), NOW()),
(33, 'STARBUCKS-HOUSE-1KG', JSON_OBJECT('规格', '1.13kg', '烘焙', '中度'), 268.00, 120, 0, '/assets/products/real/starbucks-house-blend.jpg', NOW(), NOW()),
(34, 'COKE-ZERO-24', JSON_OBJECT('规格', '330ml×24', '类型', '零糖'), 69.90, 200, 0, '/assets/products/real/coca-cola-zero.jpg', NOW(), NOW()),
(35, 'IKEA-POANG', JSON_OBJECT('类型', '扶手椅', '框架', '曲木'), 799.00, 65, 0, '/assets/products/real/ikea-poang.jpg', NOW(), NOW()),
(36, 'HAIER-501L', JSON_OBJECT('容量', '501L', '类型', '十字对开门'), 4999.00, 28, 0, '/assets/products/real/haier-refrigerator.jpg', NOW(), NOW()),
(37, 'DYSON-360-VIS-NAV', JSON_OBJECT('类型', '扫地机器人', '颜色', '银灰'), 5999.00, 30, 0, '/assets/products/real/dyson-v12.jpg', NOW(), NOW()),
(38, 'LEGO-CITY-60130', JSON_OBJECT('颗粒', '754', '年龄', '6-12岁'), 1299.00, 45, 0, '/assets/products/real/lego-technic-ferrari.jpg', NOW(), NOW()),
(39, 'PAMPERS-M54', JSON_OBJECT('尺码', 'M', '数量', '54片'), 189.00, 200, 0, '/assets/products/real/pampers-diapers.jpg', NOW(), NOW()),
(40, 'ROYAL-CANIN-ADULT-2KG', JSON_OBJECT('规格', '2kg', '适用', '成年猫'), 259.00, 100, 0, '/assets/products/real/royal-canin-cat-food.webp', NOW(), NOW());

ALTER TABLE product AUTO_INCREMENT = 41;

COMMIT;
