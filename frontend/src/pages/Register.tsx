import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import axios from 'axios';
import { useMutation } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiClient } from '../api/client';
import { config } from '../config';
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
    getValues,
    formState: { errors },
  } = useForm<RegisterFormValues>({ resolver: zodResolver(registerSchema) });

  const registration = useMutation({
    mutationFn: async (values: RegisterFormValues): Promise<void> => {
      // Public endpoint, called directly on auth-service (like /userinfo). The gateway only handles
      // CORS for /api/v1/** now, so /auth/** preflights through it have no CORS headers.
      await apiClient.post(`${config.oidcAuthority}/api/v1/users/register`, values);
    },
  });

  const onSubmit = handleSubmit((values) => registration.mutate(values));

  const alreadyExists =
    registration.isError &&
    axios.isAxiosError(registration.error) &&
    registration.error.response?.status === 409;

  // Registration creates the account but not a browser session, so we show an explicit success step
  // (it previously redirected straight to the IdP login, which looked like a failure) and let the
  // user start the sign-in from here.
  if (registration.isSuccess) {
    return (
      <main className="mx-auto mt-24 max-w-md rounded-lg border border-slate-200 bg-white p-8 text-center">
        <h1 className="text-2xl font-bold">Account created 🎉</h1>
        <p className="mt-2 text-slate-600">
          You can now sign in as <strong>{getValues('email')}</strong>.
        </p>
        <button
          type="button"
          onClick={() => void login()}
          className="mt-6 w-full rounded bg-slate-900 px-4 py-2 text-white"
        >
          Continue to sign in
        </button>
      </main>
    );
  }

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
          alreadyExists ? (
            <p role="alert" className="text-sm text-red-600">
              An account with that email already exists.{' '}
              <Link to="/" className="underline">Sign in instead</Link>.
            </p>
          ) : (
            <p role="alert" className="text-sm text-red-600">Couldn’t create your account — please try again.</p>
          )
        )}
      </form>
      <p className="mt-4 text-sm text-slate-500">
        Already have an account? <Link to="/" className="underline">Sign in</Link>.
      </p>
    </main>
  );
}
