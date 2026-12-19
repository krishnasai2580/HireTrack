import assert from 'node:assert/strict'
import test from 'node:test'
import { isPasswordResetEntry } from '../src/utils/passwordResetRouting.js'

test('recognizes legacy reset-link entries for safe redirect to the Admin-reviewed request page', () => {
  const url = new URL('https://hiretrack.example/?reset-password#token=fragment-only-token')
  assert.equal(isPasswordResetEntry(url.pathname, url.search), true)
})

test('recognizes legacy direct reset routes for safe redirect', () => {
  assert.equal(isPasswordResetEntry('/reset-password', ''), true)
  assert.equal(isPasswordResetEntry('/reset-password/', ''), true)
})

test('does not treat ordinary root navigation as a reset request', () => {
  assert.equal(isPasswordResetEntry('/', ''), false)
  assert.equal(isPasswordResetEntry('/', '?from=email'), false)
})
