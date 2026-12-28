# 震析 · Spring Boot + MySQL 版

MSHD 2.0 软件工程课程项目。Vue 3 + ECharts 前端由 Spring Boot 3.5.11 内嵌 Tomcat 托管，Spring JDBC 和 HikariCP 连接 MySQL 8.4。打包后的项目只需 Java 和 MySQL。仅供本机教学，不要发布至公网或导入敏感信息。

## 灾情地图

![康定演示事件的应急地图](examples/atlas.png)

打开 [灾情地图](http://127.0.0.1:3010/#1)，默认聚焦最新事件。默认只使用项目内资源。

- **离线地图**支持拖动、缩放和逐级浏览。点击省、市边界向下钻取，点击区县可按 Excel 区划码筛选关联事件。红色同心圆分别表示距震中 10、30、50、100 公里，虚线指向视野内最近的至多 8 个区县参考点。它们仅作距离参考，不能用于判断烈度或灾害范围。测距模式下连续点击地图可累计距离，再次点击测距清空。
- **在线街道**仅在主动切换时向 OpenStreetMap 请求当前视野的瓦片。网络不可用时自动切回离线图层。适用于低频课堂演示，禁止批量缓存在线瓦片。参见 [OSM 瓦片使用规则](https://operations.osmfoundation.org/policies/tiles/)。
- **分级统计**按当前过滤条件对在用上报计数，按缩放级别切换省、市、区县。颜色深浅相对于视野内最大值。统计依据为编码所属地区，直辖市及部分直管县按底图提供的实际层级显示。全国按钮清除筛选。
- **现场与震中**在灾情详情点击“标注现场”，填写独立的 WGS84 现场坐标。点击“地图定位”可查看该记录，点击现场标记可返回详情。上报热力优先绘制有现场坐标的记录，筛选结果完全没有现场坐标时才按震中聚合，缺少震中坐标的事件不参与该聚合。时间轴按发震时间累计显示事件。
- **区划联选**在地图、编码中心和事件录入中可依次选择省、市、县、乡镇、村。以 63 → 6326 → 632626 → 632626200 → 632626200206 为例，选到青海省果洛藏族自治州玛多县黄河乡果洛新村。老师提供的原表没有经纬度，乡镇、村的选择只筛选业务数据，定位时明确提示使用区县参考点。仅在县代码和名称均一致时匹配参考点，共匹配 2675 个县级节点。未匹配的区域不会虚构坐标。

### 数据来源与更新

- 原始 Excel 的 9 个工作表对应 29 个省级、316 个市级、2832 个县级、39327 个乡镇级和 589096 个村级节点，共 631600 个。广东、海南等缺失的区划仍能在底图浏览，但没有原表提供的村级编码。运行 node regions.cjs 可按原始列重新生成压缩资源，无需读取旧业务数据库。
- 离线底图使用 [DataV 区划边界整理数据](https://github.com/xiedajian/china-geojson-offline) 和 [Natural Earth 1:10m 矢量数据](https://github.com/nvkelso/natural-earth-vector/tree/master/geojson)。边界经坐标转换和简化，路网、水系为示意级精度，仅作课程演示。不同数据源存在年份差异。
- 常规构建直接使用 public/atlas 和 src/main/resources/centers.tsv。重建底图时将上述边界数据解压到 .tools/china-geojson-offline-main/data，将 ne_10m_roads.geojson、ne_10m_rivers_lake_centerlines.geojson、ne_10m_lakes.geojson 分别保存成 .tools/roads.json、.tools/rivers_lake_centerlines.json、.tools/lakes.json，执行 node geodata.mjs。资源导入只在对应表为空时执行，更新数据版本需先备份并另行迁移。
- 首次升级自动增建 admin_area、county_center 和 report_location 表，旧 region、事件和上报表保持兼容。首次初始化比日常启动耗时更长，请等待 Started ZhenxiApplication。

## 从 GitHub 源码构建

准备 JDK 17 或更高版本、Maven 3.9 和 Node.js 22.18。克隆仓库后在项目根目录依次执行以下命令，先构建 Vue 页面，再由 Maven 把页面和后端打入同一个 JAR。

~~~shell
npm ci
npm run build
mvn package
~~~

生成 `target/zhenxi.jar` 后，按下方说明启动。仓库已包含初始化所需的压缩区划数据和演示数据，无需原始 Excel。

![震析指挥大屏](examples/screen.png)

## Windows 快速运行

1. 使用 JDK 17 或以上，本机验证环境为 JDK 24。在已构建的项目或解压后的发行包中双击“启动系统.cmd”。新电脑首次会从 MySQL 官方归档下载 Windows x64 版 8.4.6（约 261 MB），校验压缩包并解压到 .tools。若离线，可预先将 mysql-8.4.6-winx64 文件夹放入 .tools。系统需具备 MySQL 所需的 VC++ 运行库。
2. 首次启动脚本在 data/mysql 创建独立实例，不注册系统服务。应用地址 http://127.0.0.1:3010 ，数据库仅监听 127.0.0.1:33306。启动日志显示 Started ZhenxiApplication 后打开页面。管理员 admin，密码 Zhenxi2026。访客可以查看与下载。默认会话有效期 24 小时，服务重启后重新登录。
3. 启动脚本前台运行 Java，按 Ctrl+C 停止应用。MySQL 保持运行，可在项目根目录执行 powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\mysql-local.ps1 -Stop 关闭项目数据库。先停止 Java 再关闭数据库。不要同时启动多个占用同一端口的实例。
4. data/local.properties 保存本项目随机生成的数据库应用账号密码，data/admin.cnf 仅供本机管理，data/test.properties 仅供测试。不要分享 data 目录。数据库管理员账号和网页账号相互独立。备份业务数据可用 mysqldump，或在停止 MySQL 后备份整个 data 目录。

## 使用已有 MySQL

使用 MySQL 8.4，创建独立的空库 zhenxi（utf8mb4）并授予专用账号该库的 CREATE、REFERENCES、INDEX、SELECT、INSERT、UPDATE、DELETE 权限。max_allowed_packet 建议 128 MB。此方式直接运行 JAR，跳过 Windows 免安装实例脚本。以下命令在 PowerShell 执行，密码使用本机环境变量传入。

~~~powershell
$env:DB_PORT='3306'
$env:DB_HOST='127.0.0.1'
$env:DB_NAME='zhenxi'
$env:SPRING_DATASOURCE_USERNAME='你的应用账号'
$env:SPRING_DATASOURCE_PASSWORD='你的数据库密码'
java -jar target/zhenxi.jar
~~~

启动时执行 src/main/resources/schema.sql 创建缺失表。region 表为空时批量导入 regions.tsv.gz 内的 589096 个地区；settings 表已有记录时跳过业务初始化。新工作区首次启动默认加载 demo.json，模拟数据与真实业务数据分开标记。此项目未接入实时震情数据源。

## 旧系统迁移与回退

本机已完成一次迁移，无须重新执行。旧 data/quakes.db 和 regions.db 保留作备份，Java 运行期间不会读取或写入这两个 SQLite 文件。迁移后新增的 MySQL 记录不会回写旧库。旧版程序可从原版 Zhenxi-MSHD2.zip 恢复至独立目录。

如需迁移另一份旧数据，先停止旧服务，将旧库及配套 WAL 文件复制到新工作区 data 下，在首次启动空 MySQL 库前使用 Node.js 22.18 执行 node migrate.mjs，导出 data/legacy.json。Java 初始化会优先导入这份快照，保留原事件、记录编号、时间戳、附件、用户密码散列、策略和操作日志。快照含私有数据，不应打包。若需重新生成区划资源，将老师提供的 region_code(1).xls 放在根目录，安装开发依赖后执行 node regions.cjs，再重新打包。常规启动不需要 Node.js 或原始表。

## 开发与测试

- IDEA 打开根目录 pom.xml，使用 Maven 和 JDK 17 以上。MySQL 启动后，运行 cn.zhenxi.ZhenxiApplication。工作目录设为项目根目录。
- 前端使用 Node.js 22.18，执行 npm ci、npm run build，再执行 mvn package 生成含前端的 target/zhenxi.jar。开发时运行 npm run dev，Vite 将 /api 转发到 3010。后端单独编译时使用现有 dist。
- mvn test 包含 4 个 JUnit 测试。npm test 运行 49 次 HTTP 检查。npm run test:ui 使用本机 Chrome 检查 9 个页面和录入流程。两种 npm 测试依赖已构建的 JAR、当前工作区的本地 MySQL 脚本及开发依赖，分别使用 3109、3108 端口。zxtest 和 zxui 是独立的专用测试库，每次执行会清空其中的业务测试表，请勿存放个人数据。
- Java 入口和服务在 src/main/java/cn/zhenxi。Api 处理事件和记录接口，Reports 管理事务和归档，Codec 负责解码，Access 负责会话与权限，Exchange 处理 Excel、CSV 和附件，Bootstrap 完成初始化。前后端共享 src/main/resources/dictionary.json。
- 地图来自[阿里云 DataV 省级边界](https://geo.datav.aliyun.com/areas_v3/bound/100000_full.json)，前端离线渲染，仅作课程展示。

## 三分钟演示

1. 进入综合概览，切换灾情分类和数据来源。首页汇总当前在用记录，事件数包含尚未上报的事件。小折线按近 14 天入库时间展示当前记录对应的累计数量。
2. 登录后进入编码中心，点击载入示例。对照需求书，查看果洛新村、2021-05-22 02:04:00、后方地震应急指挥部、文字、砖木、一般损坏面积。点击“使用此编码录入”，填写 500 平方米并保存。相同编码再次上报会保留独立记录。
3. 进入数据交换下载模板。保持首列为文本，第二列写指标与单位。可同时上传示例文件夹中的 CSV 和图像，检查失败行提示。图像、音频、视频用 36 位编码命名，另加扩展名，例如 632626200206202105220204001011302001.png。支持 JPG、JPEG、PNG、WEBP、GIF、MP3、WAV、M4A、MP4、WEBM、PDF、TXT。实际播放取决于浏览器支持。每次最多 20 个文件，每个不超过 32 MB。
4. 灾情管理中按事件、类别、载体或关键词检索。点击记录查看编码和附件，文字数据可修改。Excel 输出范围为全部在用记录或指定事件，媒体列导出文件名，原文件从详情下载。
5. 灾情地图中选择事件，拖动或缩放地图，按震级和灾情筛选，播放按发震时间排序的累计事件。右上角显示器按钮进入指挥大屏。星标是震中，独立的现场标记对应有坐标的灾情上报，未推算实际受灾范围。导入未登记事件后，进入地震事件编辑名称、经纬度、震级与深度即可上图。
6. 归档一条记录，在归档管理中恢复。默认保留 90 天，服务启动、每小时和修改保留天数时按入库时间检查。恢复会重置入库时间。归档移出在用列表，管理员可手动永久清空归档。事件本身保留，删除事件前需清除全部关联记录。
7. 管理员在系统管理查看最近 100 条写入日志、添加录入员或只读用户、清除演示数据。首次启动自动生成 8 起模拟事件、59 条在用上报及 6 条已归档上报。归档管理中搜索“四川”可查到雅安、康定各 1 条。清除演示数据时仍有用户上报的事件会保留。停止服务后备份整个 data 目录即可保存业务库、媒体与账号。

## 接口

请求基址 http://127.0.0.1:3010/api 。默认 JSON。写接口需要先 POST /login，使用返回 token 组成 Authorization 请求头，值为 Bearer 加一个空格和 token。浏览器也可用登录 Cookie。只读用户能查阅，录入员可以新增、编辑、归档、恢复，删除、策略和用户管理仅限管理员。

|方法和路径|输入和输出|
|---|---|
|POST /login、/logout|登录提交 name、password；退出传空对象|
|GET /state|当前用户、全部事件、记录、保留天数，管理员另含账号与日志|
|GET /areas?parent=632626|返回子节点的 code、label、villages 和可用的区县参考坐标。不传 parent 返回省级节点|
|GET /areas/632626200206|按 12 位编码查询五级名称路径|
|PUT /records/:id/location|录入员或管理员提交 lon、lat 数值，或传 {"clear":true} 清除现场坐标；查询记录时对应 siteLon 和 siteLat|
|GET /regions?q=玛多县|地区名称子串或编码前缀，最多 40 个结果|
|POST /decode|提交 code 字符串，或 codes 字符串数组（上限 500），返回解码字段或错误|
|GET /records|可选 event、region、group、code 精确筛选，archive=1 取归档|
|POST /records|提交 code、value 或对象数组，原子写入文字记录|
|PATCH /records/:id|提交 value 修改文字，或 archive 为 1 归档、0 恢复|
|DELETE /records/:id|删除指定记录及附件|
|POST /events|id 为 26 位震情码，title 为名称，lon、lat、mag、depth 为数值；按编号新增或更新|
|DELETE /events/:id|删除无关联记录的事件|
|POST /import|multipart/form-data 的 files 字段，可多文件。返回 count 与 errors。按行保留正确记录|
|GET /file/:id|按记录主键获取媒体二进制|
|GET /export|Excel，支持 template=1 或 event=震情码|
|POST /policy|days 整数 1 至 36500|
|DELETE /purge、/demo|分别清空归档和删除演示数据|
|POST /users、DELETE /users/:id|新建传 name、password、role，删除使用用户名|

PowerShell 调用示例

~~~powershell
$base = 'http://127.0.0.1:3010/api'
$session = Invoke-RestMethod "$base/login" -Method Post -ContentType 'application/json' -Body '{"name":"admin","password":"Zhenxi2026"}'
$headers = @{ Authorization = "Bearer $($session.token)" }
Invoke-RestMethod "$base/decode" -Method Post -ContentType 'application/json' -Body '{"code":"632626200206202105220204001010302001"}'
Invoke-RestMethod "$base/records" -Method Post -Headers $headers -ContentType 'application/json' -Body '{"code":"632626200206202105220204001010302001","value":"500 m2"}'
Invoke-RestMethod "$base/records?event=63262620020620210522020400"
~~~
