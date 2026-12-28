# 安装计数服务

安装计数接口：`https://1585794111-4n5qo1ch9x.ap-guangzhou.tencentscf.com`

## 请求

`POST`，请求体只有安装 UUID：

```json
{"id":"xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx"}
```

首次安装 ID 会新增计数；同一 UUID 重复请求返回同一个数字，不重复计数。响应：

```json
{"ok":true,"installs":123}
```

所有用户都可以在 App 的「设置 → 安装数」看到这个累计安装数；这个数字不是活跃用户数。

## 实现

- 腾讯云云函数（Node.js 18.15），代码见 [tencent-function.js](tencent-function.js)。
- UUID 在函数内做 SHA-256，保存到 Gitee 仓库的 `stats/installs.json`。
- `GITEE_TOKEN` 只放在云函数环境变量里，不进仓库。
- App 只发送随机安装 UUID；不发送设备型号、系统版本、账号或位置。
- 覆盖安装保留 UUID，不重复计数；卸载重装或清除应用数据会生成新 UUID。

## 部署

1. 创建云函数，运行时 Node.js 18，入口 `index.main_handler`，执行角色 `SCF_QcsRole`。
2. 将 `tencent-function.js` 作为函数代码，环境变量设置 `GITEE_TOKEN`。
3. 创建 HTTP 触发器（函数 URL），鉴权设为无。
4. 函数 URL 即上面的接口地址。

`installs.json` 只保存哈希，不保存原始 UUID。
