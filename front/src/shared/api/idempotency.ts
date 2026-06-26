const IDEMPOTENCY_KEY_HEADER = 'Idempotency-Key'
const IDEMPOTENCY_KEY_PREFIX = 'whatif-command'

export function withIdempotencyKey(headers?: HeadersInit): Headers {
  const nextHeaders = new Headers(headers)

  if (!nextHeaders.has(IDEMPOTENCY_KEY_HEADER)) {
    nextHeaders.set(IDEMPOTENCY_KEY_HEADER, createIdempotencyKey())
  }

  return nextHeaders
}

function createIdempotencyKey(): string {
  return `${IDEMPOTENCY_KEY_PREFIX}-${createRandomId()}`
}

function createRandomId(): string {
  if (typeof globalThis.crypto?.randomUUID === 'function') {
    return globalThis.crypto.randomUUID()
  }

  if (typeof globalThis.crypto?.getRandomValues === 'function') {
    return createRandomHex()
  }

  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`
}

function createRandomHex(): string {
  const bytes = new Uint8Array(16)
  globalThis.crypto.getRandomValues(bytes)
  return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('')
}
