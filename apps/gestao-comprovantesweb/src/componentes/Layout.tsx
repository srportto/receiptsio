import { AppShell, Group, NavLink, Title } from '@mantine/core';
import { Link, Outlet, useLocation } from 'react-router';

const ITENS_MENU = [
  { rotulo: 'Modelos', caminho: '/modelos' },
  { rotulo: 'Campos', caminho: '/campos' },
  { rotulo: 'Templates', caminho: '/templates' },
];

// Casca do portal: cabeçalho, menu lateral e a tela da rota atual.
export function Layout() {
  const { pathname } = useLocation();
  // `/` é a lista de modelos, então o item Modelos fica ativo nas duas rotas.
  const ativo = (caminho: string) => pathname === caminho || (caminho === '/modelos' && pathname === '/');

  return (
    <AppShell header={{ height: 56 }} navbar={{ width: 200, breakpoint: 'sm' }} padding="md">
      <AppShell.Header>
        <Group h="100%" px="md">
          <Title order={4}>Gestão do catálogo de comprovantes</Title>
        </Group>
      </AppShell.Header>
      <AppShell.Navbar p="xs">
        {ITENS_MENU.map((item) => (
          <NavLink
            key={item.caminho}
            component={Link}
            to={item.caminho}
            label={item.rotulo}
            active={ativo(item.caminho)}
          />
        ))}
      </AppShell.Navbar>
      <AppShell.Main>
        <Outlet />
      </AppShell.Main>
    </AppShell>
  );
}
