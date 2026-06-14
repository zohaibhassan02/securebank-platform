import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useMutation } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiClient } from '../api/client';
import { useAuth } from '../auth/useAuth';

const registerSchema = z.object({
  email: z.string().email('Enter a valid email'),
  password: z.string().min(12, 'Use at least 12 characters'),
});

type RegisterFormValues = z.infer<typeof registerSchema>;

export function Register() {
  const { login } = useAuth();
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<RegisterFormValues>({ resolver: zodResolver(registerSchema) });

  const registration = useMutation({
    mutationFn: async (values: RegisterFormValues): Promise<void> => {
      // Public endpoint, routed through the gateway (/auth -> auth-service).
      await apiClient.post('/auth/api/v1/users/register', values);
    },
    onSuccess: () => {
      // Hand off to the OIDC login so the new user authenticates via the IdP.
      void login();
    },
  });

  const onSubmit = handleSubmit((values) => registration.mutate(values));

  return (
    <main className="mx-auto mt-24 max-w-md rounded-lg border border-slate-200 bg-white p-8">
      <h1 className="text-2xl font-bold">Create your account</h1>
      <form onSubmit={onSubmit} noValidate className="mt-6 space-y-4" aria-label="Register">
        <div>
          <label htmlFor="email" className="block text-sm font-medium">Email</label>
          <input id="email" type="email" className="mt-1 w-full rounded border border-slate-300 px-3 py-2" {...register('email')} />
          {errors.email && <p role="alert" className="mt-1 text-sm text-red-600">{errors.email.message}</p>}
        </div>
        <div>
          <label htmlFor="password" className="block text-sm font-medium">Password</label>
          <input id="password" type="password" className="mt-1 w-full rounded border border-slate-300 px-3 py-2" {...register('password')} />
          {errors.password && <p role="alert" className="mt-1 text-sm text-red-600">{errors.password.message}</p>}
        </div>

        <button type="submit" disabled={registration.isPending} className="w-full rounded bg-slate-900 px-4 py-2 text-white disabled:opacity-50">
          {registration.isPending ? 'Creating…' : 'Register & sign in'}
        </button>
        {registration.isError && (
          <p role="alert" className="text-sm text-red-600">Could not register — that email may already be in use.</p>
        )}
      </form>
      <p className="mt-4 text-sm text-slate-500">
        Already have an account? <Link to="/" className="underline">Sign in</Link>.
      </p>
    </main>
  );
}
