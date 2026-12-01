export const DEMO = {
  dealershipId: "550e8400-e29b-41d4-a716-446655440010",
  vehicles: [
    {
      id: "550e8400-e29b-41d4-a716-446655440031",
      label: "Alex — VIN …4352",
      customerId: "550e8400-e29b-41d4-a716-446655440021",
    },
    {
      id: "550e8400-e29b-41d4-a716-446655440032",
      label: "Blair — VIN …0312",
      customerId: "550e8400-e29b-41d4-a716-446655440022",
    },
  ],
  serviceTypes: [
    { id: "550e8400-e29b-41d4-a716-446655440041", label: "Oil change (60m)" },
    { id: "550e8400-e29b-41d4-a716-446655440042", label: "Diesel service (120m)" },
  ],
};

export const OIDC = {
  authority: "http://localhost:8081/realms/appointment-scheduler",
  clientId: "appointment-scheduler-api",
  redirectUri: `${window.location.origin}/callback.html`,
  scopes: "openid scheduling:book",
};