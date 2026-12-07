import { useEffect, useState, type ReactNode } from 'react';
import { Link as RouterLink, NavLink, useLocation, useNavigate } from 'react-router-dom';
import {
  AppBar, Avatar, Badge, Box, Button, Container, Divider, Drawer, IconButton, List, ListItemButton, ListItemIcon,
  ListItemText, Menu, MenuItem, Stack, Tab, Tabs, Toolbar, Tooltip, Typography,
} from '@mui/material';
import AddRounded from '@mui/icons-material/AddRounded';
import KeyboardArrowDownRounded from '@mui/icons-material/KeyboardArrowDownRounded';
import AutoStoriesRounded from '@mui/icons-material/AutoStoriesRounded';
import SearchRounded from '@mui/icons-material/SearchRounded';
import EditNoteRounded from '@mui/icons-material/EditNoteRounded';
import StyleRounded from '@mui/icons-material/StyleRounded';
import EventRounded from '@mui/icons-material/EventRounded';
import GroupsRounded from '@mui/icons-material/GroupsRounded';
import FolderRounded from '@mui/icons-material/FolderRounded';
import CloudUploadRounded from '@mui/icons-material/CloudUploadRounded';
import NotificationsRounded from '@mui/icons-material/NotificationsRounded';
import AdminPanelSettingsRounded from '@mui/icons-material/AdminPanelSettingsRounded';
import LogoutRounded from '@mui/icons-material/LogoutRounded';
import DarkModeRounded from '@mui/icons-material/DarkModeRounded';
import LightModeRounded from '@mui/icons-material/LightModeRounded';
import MenuRounded from '@mui/icons-material/MenuRounded';
import { useAuth } from '../auth';
import { useColorMode } from '../colorMode';
import { FlashArea, useFlash } from '../flash';
import { api } from '../api';

const NAV = [
  { to: '/materials', label: 'Medžiaga', icon: <SearchRounded /> },
  { to: '/notes', label: 'Konspektai', icon: <EditNoteRounded /> },
  { to: '/flashcards', label: 'Kortelės', icon: <StyleRounded /> },
  { to: '/calendar', label: 'Kalendorius', icon: <EventRounded /> },
  { to: '/groups', label: 'Grupės', icon: <GroupsRounded /> },
];

/** „+ Kurti“ meniu: greitieji veiksmai, kad nereikėtų ieškoti reikiamo puslapio. */
const CREATE_ITEMS = [
  { to: '/materials/new', testId: 'create-upload', label: 'Įkelti medžiagą', icon: <CloudUploadRounded fontSize="small" /> },
  { to: '/notes', testId: 'create-note', label: 'Naujas konspektas', icon: <EditNoteRounded fontSize="small" /> },
  { to: '/flashcards', testId: 'create-flashcards', label: 'Naujas kortelių rinkinys', icon: <StyleRounded fontSize="small" /> },
  { to: '/calendar', testId: 'create-assessment', label: 'Naujas atsiskaitymas', icon: <EventRounded fontSize="small" /> },
];

const ADMIN_NAV = [
  { to: '/admin/reports', label: 'Pranešimai apie turinį' },
  { to: '/admin/users', label: 'Vartotojai' },
  { to: '/admin/catalog', label: 'Klasifikatoriai' },
  { to: '/admin/audit', label: 'Veiksmų žurnalas' },
];

export default function Layout({ children }: { children: ReactNode }) {
  const { me, setMe } = useAuth();
  const { mode, toggle } = useColorMode();
  const flash = useFlash();
  const navigate = useNavigate();
  const location = useLocation();
  const [unread, setUnread] = useState(0);
  const [drawer, setDrawer] = useState(false);
  const [createAnchor, setCreateAnchor] = useState<HTMLElement | null>(null);

  useEffect(() => {
    if (!me) return;
    const load = () => api<{ count: number }>('/api/notifications/unread').then((r) => setUnread(r.count)).catch(() => {});
    load();
    window.addEventListener('notifications:changed', load);
    return () => window.removeEventListener('notifications:changed', load);
  }, [me, location.pathname]);

  const logout = async () => {
    await api('/api/auth/logout', { method: 'POST' }).catch(() => {});
    setMe(null);
    flash.success('Atsijungėte.', '/login');
    navigate('/login');
  };

  const adminSection = location.pathname.startsWith('/admin');

  return (
    <Box sx={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
      <AppBar position="sticky" elevation={0}>
        <Toolbar sx={{ gap: { xs: 0.5, sm: 1.5 }, minHeight: { xs: 60, md: 68 } }}>
          {me && (
            <IconButton color="inherit" sx={{ display: { md: 'none' } }} onClick={() => setDrawer(true)} aria-label="Meniu">
              <MenuRounded />
            </IconButton>
          )}
          <Stack component={RouterLink} to="/materials" direction="row" spacing={1.2}
                 sx={{ alignItems: 'center', color: 'inherit', textDecoration: 'none', mr: { xs: 0, sm: 2 }, minWidth: 0 }}>
            <Box sx={{ width: 36, height: 36, borderRadius: 2.5, display: 'grid', placeItems: 'center',
              bgcolor: 'rgba(255,255,255,0.16)', border: '1px solid rgba(255,255,255,0.25)' }}>
              <AutoStoriesRounded fontSize="small" />
            </Box>
            <Typography variant="h5" component="span" sx={{ fontSize: '1.2rem', letterSpacing: '-0.01em' }}>
              Konspektai
            </Typography>
          </Stack>

          {me && (
            <Stack direction="row" spacing={0.5} sx={{ display: { xs: 'none', md: 'flex' } }}>
              {NAV.map((item) => (
                <Tooltip key={item.to} title={item.label} sx={{ display: { md: 'block', xl: 'none' } }}>
                  <Button component={NavLink} to={item.to} color="inherit" startIcon={item.icon} aria-label={item.label}
                          sx={{ opacity: 0.85, minWidth: { md: 0, xl: 64 }, px: { md: 1.25, xl: 1.5 },
                            '&.active': { opacity: 1, bgcolor: 'rgba(255,255,255,0.16)' },
                            '& .MuiButton-startIcon': { mr: { md: 0, xl: 1 } } }}>
                    <Box component="span" sx={{ display: { xs: 'none', xl: 'inline' } }}>{item.label}</Box>
                  </Button>
                </Tooltip>
              ))}
              {me.admin && (
                <Tooltip title="Administravimas" sx={{ display: { md: 'block', xl: 'none' } }}>
                  <Button component={NavLink} to="/admin/reports" color="inherit" className="admin-link"
                          aria-label="Administravimas" startIcon={<AdminPanelSettingsRounded />}
                          sx={{ opacity: 0.85, minWidth: { md: 0, xl: 64 }, px: { md: 1.25, xl: 1.5 },
                            '&.active': { opacity: 1, bgcolor: 'rgba(255,255,255,0.16)' },
                            '& .MuiButton-startIcon': { mr: { md: 0, xl: 1 } } }}>
                    <Box component="span" sx={{ display: { xs: 'none', xl: 'inline' } }}>Administravimas</Box>
                  </Button>
                </Tooltip>
              )}
            </Stack>
          )}

          <Box sx={{ flexGrow: 1 }} />

          {me ? (
            <Stack direction="row" spacing={{ xs: 0, sm: 0.5 }} sx={{ alignItems: 'center', flexShrink: 0 }}>
              <Button variant="contained" color="secondary" startIcon={<AddRounded />}
                      endIcon={<KeyboardArrowDownRounded />} onClick={(e) => setCreateAnchor(e.currentTarget)}
                      aria-haspopup="true" aria-controls="create-menu" data-testid="create-menu-button"
                      sx={{ display: { xs: 'none', sm: 'inline-flex' }, mr: 1, fontWeight: 700 }}>
                Kurti
              </Button>
              <Menu id="create-menu" anchorEl={createAnchor} open={!!createAnchor} onClose={() => setCreateAnchor(null)}
                    slotProps={{ paper: { sx: { minWidth: 240, mt: 1 } } }}>
                {CREATE_ITEMS.map((item) => (
                  <MenuItem key={item.to} data-testid={item.testId} onClick={() => { setCreateAnchor(null); navigate(item.to); }}>
                    <ListItemIcon>{item.icon}</ListItemIcon>
                    <ListItemText primary={item.label} />
                  </MenuItem>
                ))}
              </Menu>
              <Tooltip title="Pranešimai">
                <IconButton color="inherit" component={RouterLink} to="/notifications" data-testid="nav-notifications">
                  <Badge color="secondary" badgeContent={unread > 0 ? <span data-testid="unread-count">{unread}</span> : null}>
                    <NotificationsRounded />
                  </Badge>
                </IconButton>
              </Tooltip>
              <Tooltip title={mode === 'dark' ? 'Šviesi tema' : 'Tamsi tema'}>
                <IconButton color="inherit" onClick={toggle} data-testid="theme-toggle">
                  {mode === 'dark' ? <LightModeRounded /> : <DarkModeRounded />}
                </IconButton>
              </Tooltip>
              <Button component={RouterLink} to="/account" color="inherit"
                      startIcon={<Avatar sx={{ width: 28, height: 28, fontSize: 14, bgcolor: 'secondary.main', color: '#2A1A00' }}>
                        {me.displayName.charAt(0).toUpperCase()}</Avatar>}
                      sx={{ display: { xs: 'none', lg: 'inline-flex' } }}>
                <span data-testid="nav-account">{me.displayName}</span>
              </Button>
              <Tooltip title="Atsijungti">
                <IconButton color="inherit" onClick={logout} data-testid="logout" aria-label="Atsijungti">
                  <LogoutRounded />
                </IconButton>
              </Tooltip>
            </Stack>
          ) : (
            <Stack direction="row" spacing={1}>
              <IconButton color="inherit" onClick={toggle}>{mode === 'dark' ? <LightModeRounded /> : <DarkModeRounded />}</IconButton>
              <Button color="inherit" component={RouterLink} to="/login">Prisijungti</Button>
              <Button variant="contained" color="secondary" component={RouterLink} to="/register">Registruotis</Button>
            </Stack>
          )}
        </Toolbar>
      </AppBar>

      {me?.admin && adminSection && (
        <Box sx={{ borderBottom: 1, borderColor: 'divider', bgcolor: 'background.paper' }}>
          <Container maxWidth="lg">
            <Tabs value={ADMIN_NAV.find((n) => location.pathname.startsWith(n.to))?.to ?? false} variant="scrollable">
              {ADMIN_NAV.map((n) => <Tab key={n.to} value={n.to} label={n.label} component={RouterLink} to={n.to} />)}
            </Tabs>
          </Container>
        </Box>
      )}

      <Drawer open={drawer} onClose={() => setDrawer(false)}>
        <Box sx={{ width: 270 }} role="presentation" onClick={() => setDrawer(false)}>
          <Typography variant="h5" sx={{ p: 2.5 }}>Konspektai</Typography>
          <Divider />
          <List>
            {[...NAV, { to: '/materials/new', label: 'Įkelti medžiagą', icon: <CloudUploadRounded /> },
              { to: '/materials/mine', label: 'Mano medžiaga', icon: <FolderRounded /> },
              { to: '/account', label: me?.displayName ?? 'Paskyra', icon: <Avatar sx={{ width: 24, height: 24, fontSize: 12 }}>{me?.displayName.charAt(0)}</Avatar> },
              ...(me?.admin ? [{ to: '/admin/reports', label: 'Administravimas', icon: <AdminPanelSettingsRounded /> }] : []),
            ].map((item) => (
              <ListItemButton key={item.to} component={RouterLink} to={item.to} selected={location.pathname === item.to}>
                <ListItemIcon>{item.icon}</ListItemIcon>
                <ListItemText primary={item.label} />
              </ListItemButton>
            ))}
          </List>
        </Box>
      </Drawer>

      <Container component="main" maxWidth="lg" sx={{ py: { xs: 3, md: 4 }, flexGrow: 1 }}>
        <FlashArea />
        {children}
      </Container>

      <Box component="footer" sx={{ py: 3, textAlign: 'center', color: 'text.secondary', fontSize: 13 }}>
        Konspektų ir mokymosi medžiagos bendrinimo platforma · VILNIUS TECH
      </Box>
    </Box>
  );
}
