# 网店售后办理与 Agent 系统

网店售后工作台。Java 21、Spring Boot、React、MySQL。Agent 查询订单和规则并生成草稿，提交由人工确认。

```powershell
cd backend
mvn -s .mvn/settings.xml package
cd ..\frontend
npm install
npm run dev
```

数据库账号、AUTH_SECRET 和模型地址通过环境变量注入，见 `backend/src/main/resources/application.yml`。无模型密钥时，可运行 `tools/openai-simulator`。