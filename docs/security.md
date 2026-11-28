# 威胁模型与防护清单

> 服务端口挂在公网（9443），必须假定「全世界都能敲」。下面每一条都要在代码里对上，缺一条算未完成。

## 攻击面盘点

| 面 | 若无防护的后果 | 本设计的处理 |
|---|---|---|
| 无 token 的随机扫描 | 无效请求也吃 CPU/带宽 | 401 极早期返回 + 按 IP 限流 |
| 暴力猜 token | 猜中即可读/删 | 32 字节随机（256 bit），`secrets.compare_digest` 比较，失败计数封锁 |
| app token 泄露 | 读全部内容 + 逐条删 | 只能读+删单条；软删 30 天可恢复；无批量删；无写权限 |
| admin token 泄露 | 伪造/篡改事项 | 只存服务器（不进手机、不进代码、不进日志） |
| SQL 注入 | 拖库 | 全部参数化查询，不拼字符串 |
| 路径穿越 / 任意文件读 | 读服务器文件 | **没有任何文件路径参数**，不接受上传 |
| SSRF | 借服务器打内网 | 不接受任何 URL 参数 |
| 请求体炸弹 | 内存打爆 | 64KB 上限，超了 413，先看 Content-Length 再看实际字节 |
| 日志爆盘 | 磁盘满 → 拖垮整机的 Hermes（服务器只剩 6.1G） | JSON 行日志，单文件 10MB × 5 = 50MB 上限，只记 method/path/status/token 前 6 位 |
| 连接数耗尽 | conntrack 满 → 同机其他服务连不上 | 容器 CPU/内存上限 + uvicorn `--limit-concurrency 50` |
| 接口文档泄露 | 攻击者拿到完整 API 地图 | `/docs` `/openapi.json` `/redoc` 全关 |
| 中间人抓包 | 看到便签内容与 token | 自签 HTTPS + App 内 pin 证书（不走明文 HTTP） |

## 硬性防护（14 条）

1. **scope 白名单在路由层写死**，`app` 命中 POST/PATCH 一律 403，与请求体无关。
2. **没有批量删除端点**；DELETE 只接受单个 32 位 hex `id`。
3. **软删**：只写 `deleted_at`，行保留 30 天，每日清理任务才真删。
4. **限流**：每 token 60 次/分钟；未认证按 IP 60 次/分钟；超限 429 + `Retry-After`。
5. **认证失败封锁**：同一 IP 每分钟失败 5 次 → 封 10 分钟（403 + `Retry-After`），计数在内存，重启清零。
6. **请求体 64KB 上限**，Content-Length 与实际字节都要查。
7. **参数化 SQL**，禁止任何字符串拼接进 SQL。
8. **关闭 `/docs`、`/redoc`、`/openapi.json`**。
9. **不挂静态目录、不做反代、不加 CORS**：这个端口只有这一个应用。
10. **日志脱敏**：只记 `method / path / status / token 前 6 位 / 耗时`，不记正文、不记完整 token。
11. **日志轮转**：单文件 10MB，保留 5 个，总上限 50MB。
12. **错误不回堆栈**：500 只返回 `INTERNAL`，详情写日志。
13. **HTTPS**：自签证书（10 年有效），App 侧 `network_security_config` 只信任这张证书（pin），不做系统 CA 回退。
14. **App 端删除二次确认**，确认文案写明「30 天内可在服务器恢复」。

## 明确不解决的问题（写清以免误判）

- **带宽级 DDoS**：整机一张网卡，流量打满所有服务都会慢，容器限制不到带宽。真正的大流量会被云厂商黑洞（整机封锁数小时）。
- **云流量计费**：若这台机按流量计费，被刷会产生真实账单，软件层无解，只能靠云厂商防护。
- **物理接触**：手机被拿到手上，App token 就在里面，能读能删。缓解是软删可恢复，不是加密。

## 部署侧配置（必须照抄）

```bash
# 容器资源上限
docker run -d --name hermes-remark \
  --memory=256m --memory-swap=256m --cpus=0.5 \
  --restart=unless-stopped \
  -p 9443:9443 \
  -v ~/.hermes/data/hermes_remark:/data:rw \
  hermes-remark:latest
```

```bash
# uvicorn 启动参数
uvicorn app.main:app --host 0.0.0.0 --port 9443 \
  --limit-concurrency 50 --timeout-keep-alive 15 \
  --ssl-keyfile /data/tls/key.pem --ssl-certfile /data/tls/cert.pem
```

- `--workers 1`（sqlite 单写者，多 worker 会锁冲突）
- 容器内不装浏览器、不装编译器，基础镜像 `python:3.11-slim`
- 数据库与证书挂 `/data`，容器重建不丢
