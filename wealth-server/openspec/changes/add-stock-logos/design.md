## Context

Twelve Data 的 Logo 接口返回线上 URL，现有搜索结果不含图片。

## Goals / Non-Goals

复用后端 API Key，按需加载线上 Logo。第一版不落库，不调整指数和基金图标。

## Decisions

在现有股票搜索结果中增加可空的 logoUrl。每次搜索优先补充第一条结果的 Logo，其余结果复用已有缓存。供应商调用使用有界缓存、超时和限流。前端直接使用该字段并在加载失败时展示默认图标。

## Risks / Trade-offs

供应商覆盖和额度有限。Logo 请求不得阻塞搜索结果，后端应避免记录 API Key。

