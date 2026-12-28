# 接口契约

全部请求经网关 `http://localhost:18080`。鉴权：`Authorization: Bearer desktop-token`
或 `Bearer mobile-token`，且与请求头 `X-Client-Type: DESKTOP|MOBILE` 一致，否则
401 `{"code":"UNAUTHORIZED","message":...}`。

## 预约 appointment-service

`POST /api/appointments`，可选头 `Idempotency-Key`。

```json
{"vehicleId":1,"customerName":"Alice","clientType":"DESKTOP",
 "start":"2026-02-01T10:00:00+08:00","end":"2026-02-01T11:00:00+08:00"}
```

- 201：`{id,vehicleId,customerName,clientType,start,end,status:"CONFIRMED"}`，
  start/end 为 UTC ISO（`Z`），clientType 归一大写。
- 同 Idempotency-Key 重试：200，同一 id，不新建。
- 同车 CONFIRMED 时间窗重叠：409 `TIME_CONFLICT`。
- clientType 非 DESKTOP/MOBILE：422 `INVALID_CLIENT_TYPE`。
- end<=start 或时间格式错误：422 `INVALID_WINDOW`。

`GET /api/appointments?vehicleId=`：预约数组。

## 车辆 vehicle-service

`GET /api/vehicles`、`GET /api/vehicles/{id}`：
`{id,plate,model,mileage,fuel,status}`；不存在 404 `VEHICLE_NOT_FOUND`。
`PUT /api/vehicles/{id}/reading` `{mileage,fuel,status}`：更新并回读。

## 交车 handover-service

`POST /api/handovers/checkout` `{appointmentId,vehicleId,mileage,fuel}`：
201 `{id,appointmentId,vehicleId,checkoutMileage,checkoutFuel,status:"CHECKED_OUT"}`，
车辆置 IN_USE 并写入里程/油量。
`POST /api/handovers/return` `{appointmentId,mileage,fuel}`：
合法 200 `{appointmentId,vehicleId,returnMileage,returnFuel,drivenKm,
status:"RETURNED",vehicle:{...回读}}`，车辆置 AVAILABLE；
里程倒退或油量超界 422 `INVALID_READING` 且车辆不变；
无 checkout 记录 404 `HANDOVER_NOT_FOUND`。

## 审计 audit-service

`POST /api/audit/events` `{type,ref}`；`GET /api/audit/events` 数组。
预约创建后 best-effort 写入审计，审计失败不影响预约。
