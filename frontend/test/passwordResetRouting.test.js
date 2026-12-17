import assert from 'node:assert/strict'
import test from 'node:test'
import { isPasswordResetEntry, passwordResetTokenFromHash } from '../src/utils/passwordResetRouting.js'

test('recognizes the root query route used by mobile email links after refresh', () => {
  const url = new URL('https://hiretrack.example/?reset-password#token=fragment-only-token')
  assert.equal(isPasswordResetEntry(url.pathname, url.search), true)
})

test('keeps the existing direct reset route available', () => {
  assert.equal(isPasswordResetEntry('/reset-password', ''), true)
  assert.equal(isPasswordResetEntry('/reset-password/', ''), true)
})

test('does not treat ordinary root navigation as a reset request', () => {
  assert.equal(isPasswordResetEntry('/', ''), false)
  assert.equal(isPasswordResetEntry('/', '?from=email'), false)
})

test('reads the reset token only from the URL fragment', () => {
  assert.equal(passwordResetTokenFromHash('#token=fragment-only-token'), 'fragment-only-token')
  assert.equal(passwordResetTokenFromHash('token=fragment-only-token'), 'fragment-only-token')
  assert.equal(passwordResetTokenFromHash(''), '')
})
