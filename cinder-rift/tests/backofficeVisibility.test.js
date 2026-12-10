import { after, before, test } from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createElement } from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createServer } from 'vite'
import react from '@vitejs/plugin-react'

let server
let App
let setUser
const originalWindow = globalThis.window

before(async () => {
  server = await createServer({
    root: fileURLToPath(new URL('../', import.meta.url)),
    configFile: false,
    server: { middlewareMode: true, watch: null },
    plugins: [react(), {
      name: 'backoffice-session-fixtures',
      enforce: 'pre',
      transform(_code, id) {
        if (id.endsWith('/context/AuthContext.jsx')) {
          return `
            let user = null
            export const setUser = (value) => { user = value }
            export const useAuth = () => ({ user, token: user ? 'fixture-token' : null, checking: false })
          `
        }
        if (id.endsWith('/hooks/useChallenges.js')) {
          return 'export const useChallenges = () => ({ earned: { credits: 0, points: 0 } })'
        }
      },
    }],
  })
  ;({ default: App } = await server.ssrLoadModule('/src/App.jsx'))
  ;({ setUser } = await server.ssrLoadModule('/src/context/AuthContext.jsx'))
})

after(async () => {
  if (originalWindow === undefined) delete globalThis.window
  else globalThis.window = originalWindow
  await server?.close()
})

function renderAs(role, hash = '#backoffice') {
  setUser(role ? { id: 1, role, name: 'Fixture' } : null)
  globalThis.window = { location: { hash } }
  return renderToStaticMarkup(createElement(App))
}

test('ADMIN sees the backoffice screen, all three tabs and the CSV import entry point', () => {
  const html = renderAs('ADMIN')
  assert.match(html, /BACKOFFICE AMMINISTRATIVO/)
  for (const label of ['GESTIONE CARTE', 'GESTIONE PACCHETTI', 'GESTIONE UTENTI', 'Importa csv']) {
    assert.ok(html.includes(label), `Missing backoffice control: ${label}`)
  }
  assert.match(html, /nav-item active[^>]*>.*?<span>BACKOFFICE<\/span>/s)
})

test('USER cannot see the backoffice navigation or screen through a direct hash', () => {
  const html = renderAs('USER')
  assert.doesNotMatch(html, /BACKOFFICE|GESTIONE CARTE|GESTIONE UTENTI/)
  assert.match(html, /INIZIA CAMPAGNA/)
})

test('an anonymous visitor cannot see backoffice through a direct hash', () => {
  assert.doesNotMatch(renderAs(null), /BACKOFFICE|GESTIONE CARTE|GESTIONE UTENTI/)
})

test('the web home page remains available to ADMIN', () => {
  const html = renderAs('ADMIN', '#home')
  assert.match(html, /INIZIA CAMPAGNA/)
  assert.match(html, /<span>BACKOFFICE<\/span>/)
  assert.doesNotMatch(html, /BACKOFFICE AMMINISTRATIVO/)
})
