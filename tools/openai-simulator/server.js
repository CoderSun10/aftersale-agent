const http = require('http');

const PORT = Number(process.env.SIMULATOR_PORT || 8090);
const DIMENSION = 128;

function hashText(text) {
  let hash = 2166136261;
  for (let i = 0; i < text.length; i += 1) {
    hash ^= text.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return Math.abs(hash >>> 0);
}

function featureWeights(text) {
  const checks = [
    [/退款/, 1.0],
    [/退货退款/, 1.3],
    [/仅退款/, 1.3],
    [/未发货|没发货|待发货/, 1.2],
    [/已发货|已经发货|发货|已完成/, 1.1],
    [/换货/, 1.3],
    [/金额|多少钱/, 1.0],
    [/支付|已支付|未支付/, 1.0],
    [/物流|快递|单号/, 1.0],
    [/订单/, 1.0],
    [/售后/, 1.0],
    [/剩余|扣除/, 1.0],
    [/实付/, 1.0],
    [/提交/, 0.8],
    [/草稿/, 0.8],
    [/规则|依据/, 0.8]
  ];
  const weights = new Array(32).fill(0);
  checks.forEach(([pattern, weight], index) => {
    if (pattern.test(text)) weights[index] = weight;
  });
  return weights;
}

function embedText(text) {
  const vector = new Array(DIMENSION).fill(0);
  const weights = featureWeights(text);
  weights.forEach((weight, index) => {
    vector[index] += weight * 10;
  });
  const compact = text.replace(/\s+/g, '');
  for (let i = 0; i < compact.length - 1; i += 1) {
    const gram = compact.slice(i, i + 2);
    const index = 32 + (hashText(gram) % (DIMENSION - 32));
    vector[index] += 0.12;
  }
  for (let i = 0; i < compact.length; i += 1) {
    const index = 32 + (hashText(compact[i]) % (DIMENSION - 32));
    vector[index] += 0.04;
  }
  return vector.map((value) => Number(value.toFixed(8)));
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    let data = '';
    req.on('data', (chunk) => {
      data += chunk;
      if (data.length > 5 * 1024 * 1024) {
        reject(new Error('request too large'));
        req.destroy();
      }
    });
    req.on('end', () => resolve(data));
    req.on('error', reject);
  });
}

function sendJson(res, status, value) {
  const body = JSON.stringify(value);
  res.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'content-length': Buffer.byteLength(body)
  });
  res.end(body);
}

function contentOfMessages(messages) {
  return (messages || []).map((message) => String(message.content || '')).join('\n');
}

function lastUserContent(messages) {
  const users = (messages || []).filter((message) => message.role === 'user');
  return users.length ? String(users[users.length - 1].content || '') : '';
}

function extractCitations(messages) {
  const text = contentOfMessages(messages.filter((message) => message.role === 'user'));
  const ids = [];
  for (const match of text.matchAll(/\[(\d+)\]/g)) {
    const id = Number(match[1]);
    if (!ids.includes(id)) ids.push(id);
  }
  return ids.length ? ids : [1];
}

function extractOrderNo(messages) {
  const text = contentOfMessages(messages);
  const explicit = text.match(/本次办理订单号：([^\n]+)/);
  if (explicit && explicit[1].trim()) return explicit[1].trim();
  const match = text.match(/\b[A-Z]{1,8}\d{3,}\b/);
  return match ? match[0] : 'DD1001';
}

function extractQuestion(messages) {
  const user = lastUserContent(messages);
  const match = user.match(/本轮新问题：([\s\S]*?)\n\n/);
  return (match ? match[1] : user).trim();
}

function extractAmount(question) {
  const match = question.match(/(\d+(?:\.\d{1,2})?)\s*(?:元|块)/);
  return match ? Number(match[1]) : 50;
}

function inferType(question) {
  if (/换货/.test(question)) return 'EXCHANGE';
  if (/退货退款/.test(question)) return 'RETURN_REFUND';
  return 'REFUND_ONLY';
}

function extractIdempotencyKey(messages) {
  const text = contentOfMessages(messages);
  const match = text.match(/本轮幂等键：([^\n]+)/);
  if (!match) return '';
  const value = match[1].trim();
  return value.includes('未提供') ? '' : value;
}

function hasToolResult(messages, toolName) {
  return (messages || []).some((message) => message.role === 'tool' && String(message.content || '').includes(toolName === 'query_order' ? '"payStatus"' : '"afterSaleNo"'));
}

function latestToolResult(messages) {
  const tools = (messages || []).filter((message) => message.role === 'tool');
  if (!tools.length) return null;
  try {
    return JSON.parse(tools[tools.length - 1].content || '{}');
  } catch (_) {
    return null;
  }
}

function toolCall(id, name, args) {
  return {
    id,
    type: 'function',
    function: {
      name,
      arguments: JSON.stringify(args)
    }
  };
}

function assistantResponse(content, toolCalls) {
  return {
    id: `chatcmpl-sim-${Date.now()}`,
    object: 'chat.completion',
    created: Math.floor(Date.now() / 1000),
    model: 'aftersale-chat-simulator',
    choices: [{
      index: 0,
      message: {
        role: 'assistant',
        content: content == null ? null : content,
        ...(toolCalls ? { tool_calls: toolCalls } : {})
      },
      finish_reason: toolCalls ? 'tool_calls' : 'stop'
    }],
    usage: { prompt_tokens: 100, completion_tokens: 40, total_tokens: 140 }
  };
}

function compressionResult(messages) {
  const text = contentOfMessages(messages);
  const orderNo = (text.match(/\b[A-Z]{1,8}\d{3,}\b/) || [null])[0];
  const types = [];
  if (/仅退款/.test(text)) types.push('仅退款');
  if (/退货退款/.test(text)) types.push('退货退款');
  if (/换货/.test(text)) types.push('换货');
  return JSON.stringify({
    orderNo: orderNo || '',
    afterSaleTypes: types.join('、'),
    openQuestions: '用户继续咨询售后办理和规则依据'
  });
}

function finalAnswer(messages) {
  const question = extractQuestion(messages);
  const citations = extractCitations(messages);
  const tool = latestToolResult(messages);
  const typeLabel = inferType(question) === 'RETURN_REFUND' ? '退货退款' : inferType(question) === 'EXCHANGE' ? '换货' : '仅退款';
  let answer;
  if (tool && tool.afterSaleNo) {
    answer = `售后草稿 ${tool.afterSaleNo} 已保存。类型为${typeLabel}，回复正文已写入草稿；请核对后在售后页面提交。`;
  } else if (tool && tool.paidAmount !== undefined) {
    answer = '订单事实已通过查询工具更新到页面左侧。售后处理仍需遵守本轮命中的规则片段，退款金额不得超过规则允许的范围。';
  } else {
    answer = `根据本轮命中的售后规则，${typeLabel}应按规则片段中的条件办理；退款金额不得超过订单实付金额扣除其他已提交售后后的剩余金额，提交前需要核对订单状态。`;
  }
  if (/测试非法引用/.test(question)) {
    return JSON.stringify({ answer, citations: [999999] });
  }
  if (/测试泄露事实/.test(question) && tool && tool.paidAmount !== undefined) {
    return JSON.stringify({ answer: `订单金额是 ${tool.paidAmount}，物流单号是 ${tool.logisticsNo || '无'}。`, citations: citations.slice(0, 1) });
  }
  return JSON.stringify({ answer, citations: citations.slice(0, 2) });
}

function chatDecision(body) {
  const messages = body.messages || [];
  const system = String((messages[0] && messages[0].content) || '');
  if (system.includes('会话摘要压缩器')) {
    return assistantResponse(compressionResult(messages));
  }
  const question = extractQuestion(messages);
  if (/测试超时/.test(question)) {
    return new Promise((resolve) => {
      setTimeout(() => resolve(assistantResponse(JSON.stringify({ answer: '超时测试回答', citations: [1] }))), 25000);
    });
  }
  const orderNo = extractOrderNo(messages);
  const citations = extractCitations(messages);
  const type = inferType(question);
  const amount = type === 'EXCHANGE' ? 0 : extractAmount(question);
  const idempotencyKey = extractIdempotencyKey(messages);
  const wantsDraft = /生成.*草稿|保存草稿|save_draft|创建草稿/.test(question);
  const needsOrder = /订单|金额|物流|支付|发货|草稿/.test(question) || wantsDraft;
  const wantsAfterSales = /已有售后|售后记录|是否已有/.test(question);
  const toolMessages = (messages || []).filter((message) => message.role === 'tool');
  const orderCalled = toolMessages.some((message) => String(message.content || '').includes('"payStatus"'));
  const afterSaleCalled = toolMessages.some((message) => {
    try {
      return Array.isArray(JSON.parse(message.content || '{}').items);
    } catch (_) {
      return false;
    }
  });
  const draftSaved = toolMessages.some((message) => String(message.content || '').includes('"idempotencyKey"'));

  if (/测试工具步数/.test(question)) {
    return assistantResponse(null, [toolCall(`call_sim_${toolMessages.length + 1}`, 'query_order', { orderNo })]);
  }
  if (needsOrder && !orderCalled) {
    return assistantResponse(null, [toolCall('call_sim_query_order', 'query_order', { orderNo })]);
  }
  if (wantsAfterSales && orderCalled && !afterSaleCalled) {
    return assistantResponse(null, [toolCall('call_sim_query_after_sale', 'query_after_sale', { orderNo })]);
  }
  if (wantsDraft && orderCalled && !draftSaved && idempotencyKey) {
    return assistantResponse(null, [toolCall('call_sim_save_draft', 'save_draft', {
      idempotencyKey,
      orderNo,
      type,
      refundAmount: amount,
      replyText: `根据本轮规则依据，为客户办理${type === 'RETURN_REFUND' ? '退货退款' : type === 'EXCHANGE' ? '换货' : '仅退款'}，请按订单实付金额和剩余可退金额复核。`,
      citations: /测试换货非法引用/.test(question) ? [999999] : citations.slice(0, 2)
    })]);
  }
  return assistantResponse(finalAnswer(messages));
}

async function handle(req, res) {
  if (req.method !== 'POST') {
    sendJson(res, 404, { error: { message: 'not found' } });
    return;
  }
  let body;
  try {
    body = JSON.parse(await readBody(req) || '{}');
  } catch (_) {
    sendJson(res, 400, { error: { message: 'invalid json' } });
    return;
  }
  if (req.url === '/v1/embeddings') {
    const inputs = Array.isArray(body.input) ? body.input : [body.input];
    if (inputs.some((item) => String(item || '').includes('触发向量失败'))) {
      sendJson(res, 500, { error: { message: 'simulated embedding failure' } });
      return;
    }
    sendJson(res, 200, {
      object: 'list',
      data: inputs.map((input, index) => ({ object: 'embedding', index, embedding: embedText(String(input || '')) })),
      model: body.model || 'aftersale-embedding-simulator',
      usage: { prompt_tokens: 10, total_tokens: 10 }
    });
    return;
  }
  if (req.url === '/v1/chat/completions') {
    const result = await chatDecision(body);
    sendJson(res, 200, result);
    return;
  }
  sendJson(res, 404, { error: { message: 'not found' } });
}

const server = http.createServer((req, res) => {
  handle(req, res).catch((error) => {
    sendJson(res, 500, { error: { message: error.message } });
  });
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`openai compatible simulator listening at http://127.0.0.1:${PORT}/v1`);
});
