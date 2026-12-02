import assert from 'node:assert/strict';
import test from 'node:test';
import { parseBirthday, parsePasswordChange } from './account.ts';

test('birthday accepts a real past date and allows clearing', () => {
  assert.equal(parseBirthday({ birthday: '2000-02-29' }), '2000-02-29');
  assert.equal(parseBirthday({ birthday: null }), null);
  const future = `${new Date().getUTCFullYear() + 1}-01-01`;
  for (const birthday of ['2001-02-29', future, '2000-13-01', '0000-01-01', '', undefined]) {
    assert.throws(() => parseBirthday({ birthday }));
  }
});

test('password change requires a current and distinct valid new password', () => {
  assert.deepEqual(parsePasswordChange({ currentPassword: 'oldpass12', newPassword: 'newpass12' }),
    { currentPassword: 'oldpass12', newPassword: 'newpass12' });
  for (const value of [
    { currentPassword: '', newPassword: 'newpass12' },
    { currentPassword: 'oldpass12', newPassword: 'short' },
    { currentPassword: 'oldpass12', newPassword: 'x'.repeat(73) },
    { currentPassword: 'oldpass12', newPassword: 'oldpass12' }
  ]) assert.throws(() => parsePasswordChange(value));
});
