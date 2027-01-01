FROM docker.io/library/node:22.20.0-alpine3.22
WORKDIR /qa
# 只在隔离的排版测试容器内运行，无需宿主浏览器或 Node。
RUN apk add --no-cache chromium font-noto-cjk && npm install --ignore-scripts --no-audit --no-fund puppeteer-core@24.24.1 htmlparser2@10.0.0
ENTRYPOINT ["node","/qa/layout.cjs"]
