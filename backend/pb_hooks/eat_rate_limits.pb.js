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
    {
      label: "POST /api/eat/contacts/search",
      audience: "@auth",
      maxRequests: 20,
      duration: 600,
    },
    {
      label: "POST /api/eat/contacts/requests",
      audience: "@auth",
      maxRequests: 30,
      duration: 600,
    },
    {
      label: "POST /api/eat/gatherings/join",
      audience: "@auth",
      maxRequests: 10,
      duration: 600,
    },
    {
      label: "POST /api/eat/kitchens/",
      audience: "@auth",
      maxRequests: 30,
      duration: 60,
    },
    {
      label: "POST /api/eat/orders/",
      audience: "@auth",
      maxRequests: 60,
      duration: 60,
    },
    {
      label: "POST /api/eat/recipes/",
      audience: "@auth",
      maxRequests: 60,
      duration: 60,
    },
    {
      label: "PATCH /api/eat/",
      audience: "@auth",
      maxRequests: 60,
      duration: 60,
    },
    {
      label: "DELETE /api/eat/",
      audience: "@auth",
      maxRequests: 60,
      duration: 60,
    },
    {
      label: "POST /api/eat/order-items/",
      audience: "@auth",
      maxRequests: 60,
      duration: 60,
    },
  ];
  e.next();
});
