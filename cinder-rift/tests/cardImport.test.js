import { afterEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { File } from 'node:buffer'
import { apiFetch, ApiError, setSessionHandlers } from '../src/services/api.js'
import { importCardsCsv, validateCardImportFile, MAX_CARD_CSV_BYTES } from '../src/services/cardImportService.js'

const originalFetch = globalThis.fetch
const csv = () => new File(['name\nScout'], 'cards.CSV', { type: 'application/octet-stream' })
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
afterEach(() => { globalThis.fetch = originalFetch; setSessionHandlers() })

test('uploads a file as multipart with Bearer authentication and browser-generated boundary', async () => {
  const file = csv()
  globalThis.fetch = async (url, options) => {
    assert.equal(url, '/api/admin/cards/import')
    assert.equal(options.method, 'POST')
    assert.equal(options.headers.Authorization, 'Bearer admin-token')
    assert.equal(options.headers['Content-Type'], undefined)
    assert.ok(options.body instanceof FormData)
    assert.equal(options.body.get('file').name, file.name)
    assert.equal(await options.body.get('file').text(), await file.text())
    return json({ importedCount: 2, cardIds: [17, 18] }, 201)
  }
  assert.deepEqual(await importCardsCsv(file, 'admin-token'), { importedCount: 2, cardIds: [17, 18] })
})

test('replays the same multipart body once after session renewal', async () => {
  let calls = 0
  let originalBody
  setSessionHandlers({ renew: async (oldToken) => { assert.equal(oldToken, 'old'); return 'new' } })
  globalThis.fetch = async (_url, options) => {
    calls++
    if (calls === 1) {
      originalBody = options.body
      return json({ detail: 'Expired' }, 401)
    }
    assert.equal(options.body, originalBody)
    assert.equal(options.headers.Authorization, 'Bearer new')
    assert.equal(options.headers['Content-Type'], undefined)
    return json({ importedCount: 1, cardIds: [19] }, 201)
  }
  await importCardsCsv(csv(), 'old')
  assert.equal(calls, 2)
})

test('rejects invalid file metadata before making a request', async () => {
  globalThis.fetch = () => { assert.fail('Unexpected request') }
  for (const file of [null, new File([], 'empty.csv'), new File(['text'], 'cards.txt'),
    { name: 'large.csv', size: MAX_CARD_CSV_BYTES + 1 }]) {
    await assert.rejects(importCardsCsv(file, 'admin'), ApiError)
  }
  assert.doesNotThrow(() => validateCardImportFile({ name: 'cards.csv', size: MAX_CARD_CSV_BYTES }))
})

test('preserves server record and field diagnostics without retrying a rejected import', async () => {
  let calls = 0
  const data = { detail: 'Invalid typeId', record: 3, field: 'typeId' }
  globalThis.fetch = async () => { calls++; return json(data, 400) }
  await assert.rejects(importCardsCsv(csv(), 'admin'), (error) => {
    assert.equal(error.status, 400)
    assert.deepEqual(error.data, data)
    return true
  })
  assert.equal(calls, 1)
})

test('rejects malformed success responses and recommends checking the catalog', async () => {
  for (const data of [{}, { importedCount: 2, cardIds: [1] }, { importedCount: 1, cardIds: [0] },
    { importedCount: 2, cardIds: [1, 1] }]) {
    globalThis.fetch = async () => json(data, 201)
    await assert.rejects(importCardsCsv(csv(), 'admin'), (error) => error.status === 502 && /Controlla il catalogo/.test(error.message))
  }
})

test('keeps JSON serialization for existing API requests', async () => {
  globalThis.fetch = async (_url, options) => {
    assert.equal(options.headers['Content-Type'], 'application/json')
    assert.equal(options.body, '{"name":"Scout"}')
    return json({ id: 20 })
  }
  assert.deepEqual(await apiFetch('/admin/cards', { method: 'POST', body: { name: 'Scout' } }), { id: 20 })
})

test('does not retry a network failure that may have occurred after commit', async () => {
  let calls = 0
  globalThis.fetch = async () => { calls++; throw new TypeError('Network failure') }
  await assert.rejects(importCardsCsv(csv(), 'admin'), (error) => error.status === 0)
  assert.equal(calls, 1)
})
