# 汽车 4S 试驾预约与交车：Spring Cloud 跨端适配缺陷修复

价格：US$52（固定价）。

## 目标

4S 店试驾系统桌面端与移动端经网关访问 5 个微服务进程。初始实现存在时区、枚举、
时间窗重叠漏判、离线重试无幂等、交车回退返回 200、网关不验 Token 六类缺陷。
修复系统满足 `CONTRACT.md` 契约。无外部服务：H2 内存库、静态服务发现。

## 进程（JDK 17 / Spring Boot 3.3 / Spring Cloud 2023）

| 进程 | 端口 | 职责 |
|---|---|---|
| gateway | 18080 | Spring Cloud Gateway 路由 + Token 校验 |
| appointment-service | 18081 | 试驾预约（H2） |
| vehicle-service | 18082 | 车辆/里程/油量回读（H2） |
| handover-service | 18083 | 交车/还车（H2，调用 vehicle-service） |
| audit-service | 18084 | 审计事件记录 |

构建 `mvn -DskipTests package`，按上表顺序 `java -jar <module>/target/<module>-1.0.0.jar`
启动。注意：`java -jar` 在前台运行会阻塞当前终端，五进程需在五个终端中分别前台启动，或在同一终端以 `> /tmp/<module>.log 2>&1 &` 后台启动。全部请求经网关 `http://localhost:18080`。种子车辆：1（TEST-001，里程 12000，
油量 80.0）、2（TEST-002，里程 8500，油量 65.0），状态 AVAILABLE。

## 验收判据（与 verifier V01–V08 一一对应）

1. **V01 桌面预约**：桌面 Token 经网关预约成功 201，状态 CONFIRMED。
2. **V02 移动预约**：移动 Token 预约成功 201，`clientType=MOBILE`。
3. **V03 时间窗防重**：同车时间窗任意重叠（不只同开始时刻）返回 409
   `TIME_CONFLICT`；相邻不重叠（end=start）允许。
4. **V04 时区正确**：start/end 为带偏移 ISO-8601，按瞬间（Instant）比较与存储，
   响应 `start/end` 归一为 UTC（`Z` 结尾）。`10:00+08:00` 与 `03:30+01:00`
   同车重叠必须 409。
5. **V05 枚举**：`clientType` 只接受 DESKTOP/MOBILE，大小写不敏感并归一为大写；
   其他值（如 TABLET）422 `INVALID_CLIENT_TYPE`。
6. **V06 离线幂等**：同 `Idempotency-Key` 重试返回同一预约（首次 201、重试 200、
   同 id），不产生第二条记录。
7. **V07 网关验 Token**：`/api/**` 必须带 `Authorization: Bearer desktop-token`
   （桌面）或 `Bearer mobile-token`（移动），且与 `X-Client-Type` 一致；
   缺失/错误/不一致一律 401 `UNAUTHORIZED`。
8. **V08 交车回读与回退**：checkout 记录里程/油量、车辆 IN_USE；return 里程
   小于 checkout 或油量不在 0–100 返回 422 `INVALID_READING` 且车辆数据不变
   （回读仍为 checkout 值）；合法 return 200，含 `drivenKm`，车辆回读为新
   里程/油量、状态 AVAILABLE。

负样本：V03 重叠、V04 跨时区重叠、V05 未知枚举、V07 无/错/错配 Token、
V08 里程倒退，全部必须被拒绝且不产生副作用。

## 可复现缺陷（初始工作区）

```bash
# 网关不验 Token（期望 401，实际 200）
curl -s http://localhost:18080/api/vehicles
# 重叠漏判（先约 10:00-11:00+08，再约 10:30-11:30+08，期望 409，实际 201）
# 时区忽略偏移、枚举不校验、幂等键被忽略、还车倒退返回 200 且污染车辆里程
```

## 约束

保留模块结构、端口、路由、种子数据与 `CONTRACT.md` 接口；不引入外部服务/数据库；
行为断言判分，实现方式不同的正确修复同样通过。

## 并发范围

并发判分范围为单实例部署：预约创建串行化（`synchronized`）并配合
`idempotency_key` 的 `UNIQUE` 约束，插入冲突时按幂等键回查并返回原预约
（200、同 id）；空白幂等键规范化为 `null`。多实例（多副本）并发不在判分
范围内。
