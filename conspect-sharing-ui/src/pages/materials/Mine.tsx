import { Link as RouterLink } from 'react-router-dom';
import { Box, Button, IconButton, Link, Paper, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, Tooltip } from '@mui/material';
import FolderRounded from '@mui/icons-material/FolderRounded';
import CloudUploadRounded from '@mui/icons-material/CloudUploadRounded';
import OpenInNewRounded from '@mui/icons-material/OpenInNewRounded';
import EditRounded from '@mui/icons-material/EditRounded';
import DeleteOutlineRounded from '@mui/icons-material/DeleteOutlineRounded';
import { api } from '../../api';
import { PageLoader, useFmt } from '../../auth';
import { useConfirm } from '../../confirm';
import { useFlash } from '../../flash';
import { fmtRating } from '../../format';
import { errorMessage, useApi } from '../../useApi';
import type { MineRow } from '../../types';
import EmptyState from '../../components/EmptyState';
import PageHeader from '../../components/PageHeader';
import StatusChip from '../../components/StatusChip';

function linkFor(m: MineRow) {
  if (m.status === 'DRAFT' && m.form === 'NOTE') return `/notes/${m.id}`;
  if (m.status === 'DRAFT' && m.form === 'FLASHCARDS') return `/flashcards/${m.id}`;
  return `/materials/${m.id}`;
}

/** Failinę medžiagą galima redaguoti ir šalinti tiesiai iš sąrašo; konspektus/kortelių rinkinius – per jų redaktorių. */
const isFileMaterial = (m: MineRow) => m.form === 'FILE';

export default function Mine() {
  const fmt = useFmt();
  const flash = useFlash();
  const confirm = useConfirm();
  const { data, reload } = useApi<MineRow[]>('/api/materials/mine');

  const remove = async (m: MineRow) => {
    if (!(await confirm(`Ar tikrai pašalinti „${m.title}“? Šio veiksmo atšaukti nebus galima.`, { confirmLabel: 'Pašalinti' }))) return;
    try {
      const result = await api<{ message: string }>(`/api/materials/${m.id}`, { method: 'DELETE' });
      flash.success(result.message);
      await reload();
    } catch (e) {
      flash.error(errorMessage(e));
    }
  };

  return (
    <>
      <PageHeader title="Mano medžiaga" icon={<FolderRounded />}
                  actions={<Button component={RouterLink} to="/materials/new" variant="contained" startIcon={<CloudUploadRounded />}>Įkelti naują</Button>} />
      {!data ? <PageLoader /> : data.length === 0 ? (
        <Box sx={{ textAlign: 'center' }}>
          <EmptyState>Dar neturite medžiagos. Įkelkite pirmą failą – tai užtruks kelias sekundes.</EmptyState>
          <Button component={RouterLink} to="/materials/new" variant="contained" size="large" startIcon={<CloudUploadRounded />} sx={{ mt: 2 }}>
            Įkelti medžiagą
          </Button>
        </Box>
      ) : (
        <TableContainer component={Paper} variant="outlined">
          <Table>
            <TableHead><TableRow><TableCell>Pavadinimas</TableCell><TableCell>Forma</TableCell><TableCell>Būsena</TableCell>
              <TableCell>Atnaujinta</TableCell><TableCell>Įvertinimas</TableCell><TableCell align="right">Veiksmai</TableCell></TableRow></TableHead>
            <TableBody>
              {data.map((m) => (
                <TableRow key={m.id} hover data-testid="my-material">
                  <TableCell><Link component={RouterLink} to={linkFor(m)} sx={{ fontWeight: 600 }}>{m.title}</Link></TableCell>
                  <TableCell>{m.formLabel}</TableCell>
                  <TableCell><StatusChip status={m.status} label={m.statusLabel} testId="my-material-status" /></TableCell>
                  <TableCell>{fmt.dt(m.updatedAt)}</TableCell>
                  <TableCell>★ {fmtRating(m.ratingAvg)}</TableCell>
                  <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>
                    <Tooltip title="Atidaryti">
                      <IconButton component={RouterLink} to={linkFor(m)} aria-label={`Atidaryti: ${m.title}`} size="small">
                        <OpenInNewRounded fontSize="small" />
                      </IconButton>
                    </Tooltip>
                    {isFileMaterial(m) && (
                      <>
                        <Tooltip title="Redaguoti">
                          <IconButton component={RouterLink} to={`/materials/${m.id}/edit`} aria-label={`Redaguoti: ${m.title}`} size="small">
                            <EditRounded fontSize="small" />
                          </IconButton>
                        </Tooltip>
                        <Tooltip title="Pašalinti">
                          <IconButton onClick={() => remove(m)} aria-label={`Pašalinti: ${m.title}`} size="small" color="error">
                            <DeleteOutlineRounded fontSize="small" />
                          </IconButton>
                        </Tooltip>
                      </>
                    )}
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </>
  );
}
