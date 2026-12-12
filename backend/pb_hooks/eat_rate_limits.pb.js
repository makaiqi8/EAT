/// <reference path="../pb_data/types.d.ts" />

onBootstrap((e) => {
  const settings = e.app.settings();
  settings.rateLimits.enabled = true;
  settings.rateLimits.rules = [
    {
      label: "POST /api/eat/auth/register",
      audience: "@guest",
      maxRequests: 5,
      duration: 600,
    },
    {
      label: "POST /api/collections/users/auth-with-password",
      audience: "@guest",
      maxRequests: 10,
      duration: 600,
    },
    {
      label: "POST /api/eat/auth/recovery-token",
      audience: "@guest",
      maxRequests: 5,
      duration: 900,
    },
    {
      label: "POST /api/collections/users/confirm-password-reset",
      audience: "@guest",
      maxRequests: 5,
      duration: 900,
    },
  ];
  e.next();
});
